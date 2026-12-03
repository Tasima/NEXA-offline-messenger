// NexaMeshController - MeshController over the NexaApp lifecycle methods (advertising, discovery, service).
package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.repository.MeshController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the controller needs from the app shell; [NexaAppMeshHost] in production, a fake in tests. */
interface MeshHost {
    fun isSignedIn(): Boolean
    fun hasMeshPermissions(): Boolean
    /** Encryption, DTN attach, messaging engine, `dtn.start()`; idempotent. */
    fun ensureCoreInitialized()
    /** Asks the transport to start; it answers later through [connectivity] or [transportEvents]. */
    fun startRadios(advertise: Boolean, discover: Boolean)
    fun stopAdvertising()
    fun stopDiscovery()
    fun disconnectAll()
    fun disconnectDevice(deviceId: String)
    fun ensureMessagingService()
    fun stopMessagingService()

    /** The transport's advertising, discovery and connection state (read after core init). */
    val connectivity: StateFlow<ConnectivityState>

    /** One-shot transport events; the controller reads the advertising/discovery start failures. */
    val transportEvents: Flow<NetworkingEvent>
}

/** A radio the mesh asks the transport to start. */
internal enum class MeshRadio { Advertising, Discovery }

/**
 * Every radio call runs on [mainDispatcher] (Nearby's start/stop are @MainThread, F30) and is
 * serialised by a mutex so a restart never interleaves with a sign-out.
 *
 * The phase stays [MeshPhase.Starting] from the start request until the transport shows the mesh
 * working (advertising, discovering or connected), every radio it asked for reported a start
 * failure ([MeshPhase.Failed] with Nearby's reason), or [startTimeoutMs] passes
 * ([MeshPhase.Failed] with [MeshPhase.REASON_START_TIMEOUT]). With both radios paused there is
 * nothing to wait for, so it is Running at once. A Failed start still turns Running if the radios
 * come up later. Waiting never holds the lock, so pauses, restarts and sign-out are not delayed.
 */
class NexaMeshController(
    private val host: MeshHost,
    private val scope: CoroutineScope,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val startTimeoutMs: Long = START_TIMEOUT_MS,
) : MeshController {

    companion object {
        const val RESTART_PAUSE_MS = 250L

        /** Nearby confirmed after ~4 s on the emulator and ~18 s on a first launch after install. */
        const val START_TIMEOUT_MS = 45_000L

        /** Outcome of a start attempt once the transport has answered; null while it has not. */
        internal fun startVerdict(
            link: ConnectivityState,
            status: MeshStatus,
            failures: Map<MeshRadio, String?>,
        ): MeshPhase? {
            if (link.isWorking()) return MeshPhase.Running
            val wanted = buildSet {
                if (!status.advertisingPaused) add(MeshRadio.Advertising)
                if (!status.discoveryPaused) add(MeshRadio.Discovery)
            }
            if (wanted.isEmpty()) return MeshPhase.Running
            if (!failures.keys.containsAll(wanted)) return null
            val reason = wanted.firstNotNullOfOrNull { failures[it] } ?: MeshPhase.REASON_START_FAILED
            return MeshPhase.Failed(reason)
        }

        private fun ConnectivityState.isWorking(): Boolean =
            isAdvertising || isDiscovering || connectedEndpointIds.isNotEmpty() || connectedDeviceIds.isNotEmpty()
    }

    private val lock = Mutex()
    private val _status = MutableStateFlow(MeshStatus())
    override val status: StateFlow<MeshStatus> = _status.asStateFlow()

    /** Bumped by every start and sign-out; a watcher only settles the phase of its own attempt. */
    @Volatile private var attempt = 0

    /** Guarded by [lock]. */
    private var startWatch: Job? = null

    override fun ensureStarted() {
        scope.launch { lock.withLock { start() } }
    }

    override suspend fun restartDiscovery() = lock.withLock {
        onMain { host.stopDiscovery() }
        delay(RESTART_PAUSE_MS)
        if (isActive() && !_status.value.discoveryPaused) {
            onMain { host.startRadios(advertise = false, discover = true) }
        }
    }

    /** Starting is published before the radios stop, so the phase never dips to "off". */
    override suspend fun restartAll() = lock.withLock {
        val canStart = host.isSignedIn() && host.hasMeshPermissions()
        if (canStart) beginAttempt(MeshPhase.Starting)
        onMain {
            host.stopAdvertising()
            host.stopDiscovery()
        }
        delay(RESTART_PAUSE_MS)
        if (!start() && _status.value.phase == MeshPhase.Starting) {
            _status.update { it.copy(phase = MeshPhase.Stopped) }
        }
    }

    override fun setAdvertisingPaused(paused: Boolean) {
        _status.update { it.copy(advertisingPaused = paused) }
        scope.launch {
            lock.withLock {
                when {
                    paused -> onMain { host.stopAdvertising() }
                    isActive() -> onMain { host.startRadios(advertise = true, discover = false) }
                }
            }
        }
    }

    override fun setDiscoveryPaused(paused: Boolean) {
        _status.update { it.copy(discoveryPaused = paused) }
        scope.launch {
            lock.withLock {
                when {
                    paused -> onMain { host.stopDiscovery() }
                    isActive() -> onMain { host.startRadios(advertise = false, discover = true) }
                }
            }
        }
    }

    override suspend fun disconnect(deviceId: String) {
        onMain { host.disconnectDevice(deviceId) }
    }

    override suspend fun stopForSignOut() = lock.withLock {
        beginAttempt(phase = null)
        onMain {
            host.stopAdvertising()
            host.stopDiscovery()
            host.disconnectAll()
            host.stopMessagingService()
        }
        _status.update { it.copy(phase = MeshPhase.Stopped) }
    }

    /**
     * Caller holds [lock]. Starts only for a signed-in user with the Nearby permissions; returns
     * whether it asked the radios to start. An idempotent call on a working mesh stays Running.
     */
    private suspend fun start(): Boolean {
        if (!host.isSignedIn()) return false
        if (!host.hasMeshPermissions()) {
            beginAttempt(MeshPhase.Failed(MeshPhase.REASON_PERMISSIONS))
            return false
        }
        // Running implies core init, so connectivity is only read once the transport exists.
        val alreadyWorking = _status.value.phase == MeshPhase.Running && host.connectivity.value.isWorking()
        val myAttempt = beginAttempt(if (alreadyWorking) MeshPhase.Running else MeshPhase.Starting)
        val outcome = runCatching {
            host.ensureCoreInitialized()
            startWatch = watchStart(myAttempt)
            val current = _status.value
            onMain {
                host.startRadios(advertise = !current.advertisingPaused, discover = !current.discoveryPaused)
                host.ensureMessagingService()
            }
        }
        outcome.exceptionOrNull()?.let { error ->
            beginAttempt(MeshPhase.Failed(error.message ?: MeshPhase.REASON_START_FAILED))
        }
        return outcome.isSuccess
    }

    /** Caller holds [lock]. Retires the previous attempt (and its watcher); sets [phase] if given. */
    private fun beginAttempt(phase: MeshPhase?): Int {
        startWatch?.cancel()
        startWatch = null
        val mine = ++attempt
        if (phase != null) _status.update { it.copy(phase = phase) }
        return mine
    }

    /**
     * Subscribes to the start failures before the radios are asked to start (undispatched), then
     * settles Starting into Running or Failed, and a Failed start into Running if the radios come
     * up later.
     */
    private fun watchStart(myAttempt: Int): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        val failures = MutableStateFlow<Map<MeshRadio, String?>>(emptyMap())
        val failureCollector = launch(start = CoroutineStart.UNDISPATCHED) {
            host.transportEvents.collect { event ->
                when (event) {
                    is NetworkingEvent.AdvertisingFailed -> failures.update { it + (MeshRadio.Advertising to event.reason) }
                    is NetworkingEvent.DiscoveryFailed -> failures.update { it + (MeshRadio.Discovery to event.reason) }
                    else -> Unit
                }
            }
        }
        val verdict = withTimeoutOrNull(startTimeoutMs) {
            combine(host.connectivity, _status, failures) { link, status, failed -> startVerdict(link, status, failed) }
                .filterNotNull()
                .first()
        } ?: MeshPhase.Failed(MeshPhase.REASON_START_TIMEOUT)
        failureCollector.cancel()
        settle(myAttempt, from = { it == MeshPhase.Starting }, to = verdict)
        if (verdict is MeshPhase.Failed) {
            host.connectivity.first { it.isWorking() }
            settle(myAttempt, from = { it == verdict }, to = MeshPhase.Running)
        }
    }

    private fun settle(myAttempt: Int, from: (MeshPhase) -> Boolean, to: MeshPhase) {
        _status.update { if (attempt == myAttempt && from(it.phase)) it.copy(phase = to) else it }
    }

    /** Starting or Running: the radios were asked to run, so pause toggles and refresh act now. */
    private fun isActive(): Boolean = _status.value.phase.let { it == MeshPhase.Running || it == MeshPhase.Starting }

    private suspend fun onMain(block: () -> Unit) = withContext(mainDispatcher) { block() }
}
