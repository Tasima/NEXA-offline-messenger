// NexaMeshController - MeshController over the NexaApp lifecycle methods (advertising, discovery, service).
package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.repository.MeshController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the controller needs from the app shell; [NexaAppMeshHost] in production, a fake in tests. */
interface MeshHost {
    fun isSignedIn(): Boolean
    fun hasMeshPermissions(): Boolean
    /** Encryption, DTN attach, messaging engine, `dtn.start()`; idempotent. */
    fun ensureCoreInitialized()
    fun startRadios(advertise: Boolean, discover: Boolean)
    fun stopAdvertising()
    fun stopDiscovery()
    fun disconnectAll()
    fun disconnectDevice(deviceId: String)
    fun ensureMessagingService()
    fun stopMessagingService()
}

/**
 * Every radio call runs on [mainDispatcher] (Nearby's start/stop are @MainThread, F30) and is
 * serialised by a mutex so a restart never interleaves with a sign-out.
 */
class NexaMeshController(
    private val host: MeshHost,
    private val scope: CoroutineScope,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : MeshController {

    private companion object {
        const val RESTART_PAUSE_MS = 250L
    }

    private val lock = Mutex()
    private val _status = MutableStateFlow(MeshStatus())
    override val status: StateFlow<MeshStatus> = _status.asStateFlow()

    override fun ensureStarted() {
        scope.launch { lock.withLock { start() } }
    }

    override suspend fun restartDiscovery() = lock.withLock {
        onMain { host.stopDiscovery() }
        delay(RESTART_PAUSE_MS)
        if (isRunning() && !_status.value.discoveryPaused) {
            onMain { host.startRadios(advertise = false, discover = true) }
        }
    }

    override suspend fun restartAll() = lock.withLock {
        onMain {
            host.stopAdvertising()
            host.stopDiscovery()
        }
        delay(RESTART_PAUSE_MS)
        start()
    }

    override fun setAdvertisingPaused(paused: Boolean) {
        _status.update { it.copy(advertisingPaused = paused) }
        scope.launch {
            lock.withLock {
                when {
                    paused -> onMain { host.stopAdvertising() }
                    isRunning() -> onMain { host.startRadios(advertise = true, discover = false) }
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
                    isRunning() -> onMain { host.startRadios(advertise = false, discover = true) }
                }
            }
        }
    }

    override suspend fun disconnect(deviceId: String) {
        onMain { host.disconnectDevice(deviceId) }
    }

    override suspend fun stopForSignOut() = lock.withLock {
        onMain {
            host.stopAdvertising()
            host.stopDiscovery()
            host.disconnectAll()
            host.stopMessagingService()
        }
        _status.update { it.copy(phase = MeshPhase.Stopped) }
    }

    /** Caller holds [lock]. Starts only for a signed-in user with the Nearby permissions. */
    private suspend fun start() {
        if (!host.isSignedIn()) return
        if (!host.hasMeshPermissions()) {
            _status.update { it.copy(phase = MeshPhase.Failed("permissions")) }
            return
        }
        _status.update { it.copy(phase = MeshPhase.Starting) }
        val outcome = runCatching {
            host.ensureCoreInitialized()
            val current = _status.value
            onMain {
                host.startRadios(advertise = !current.advertisingPaused, discover = !current.discoveryPaused)
                host.ensureMessagingService()
            }
        }
        _status.update {
            it.copy(phase = outcome.fold({ MeshPhase.Running }, { error -> MeshPhase.Failed(error.message) }))
        }
    }

    private fun isRunning(): Boolean = _status.value.phase == MeshPhase.Running

    private suspend fun onMain(block: () -> Unit) = withContext(mainDispatcher) { block() }
}
