// NearbyViewModel - Nearby tab state, the per-row connect state machine and discovery restarts.
package com.asylo.nexa.feature.networking

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Nearby tab (blueprint 5.9). Reads only flows (no polling, no `runBlocking`, no periodic radio
 * restarts). Pull-to-refresh restarts discovery only.
 *
 * Connect state machine per endpoint: Idle -> Requesting (`requestConnection` on [mainDispatcher])
 * -> Handshaking (endpoint connected, device ID unresolved) -> Connected (emits [NearbyEvent.OpenChat]),
 * or Failed (a failure event for that endpoint) / TimedOut (after [connectTimeoutMs]). Cancel and
 * TimedOut both drop a half-open link. A connect that turns out to be a blocked device is
 * disconnected and never opens the chat.
 *
 * @param initialPermission the Nearby permission status when the screen opened; the route pushes
 *   later changes through [NearbyAction.PermissionChanged].
 * @param locationRequired true on API <= 30, where discovery needs the location provider on.
 */
class NearbyViewModel(
    private val networking: NetworkingRepository,
    private val mesh: MeshController,
    deviceStatus: DeviceStatusRepository,
    private val selfDeviceId: () -> String,
    initialPermission: PermissionStatus,
    locationRequired: Boolean,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val connectTimeoutMs: Long = CONNECT_TIMEOUT_MS,
) : ViewModel() {

    private data class LocalState(val blockedExpanded: Boolean = false, val refreshing: Boolean = false)

    private val permission = MutableStateFlow(initialPermission)
    private val attempts = MutableStateFlow<Map<String, ConnectUi>>(emptyMap())
    private val local = MutableStateFlow(LocalState())
    private val jobs = mutableMapOf<String, Job>()

    private val _events = Channel<NearbyEvent>(Channel.BUFFERED)
    val events: Flow<NearbyEvent> = _events.receiveAsFlow()

    private val transport = combine(networking.discoveredPeers, networking.peerContacts, networking.connectivity) { d, c, l ->
        NearbyInputs(discovered = d, contacts = c, link = l)
    }

    val state: StateFlow<NearbyUiState> = combine(
        transport,
        mesh.status,
        deviceStatus.status,
        combine(permission, attempts, ::Pair),
        local,
    ) { base, meshStatus, device, (perm, running), ui ->
        val inputs = base.copy(
            mesh = meshStatus,
            device = device,
            permission = perm,
            attempts = running,
            selfDeviceId = selfDeviceId(),
            locationRequired = locationRequired,
        )
        NearbyMapper.map(inputs, ui.blockedExpanded, ui.refreshing, networking::resolveEndpoint)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NearbyUiState())

    init {
        viewModelScope.launch {
            networking.events.collect { event ->
                when (event) {
                    is NetworkingEvent.DiscoveryFailed -> message(R.string.nearby_error_discovery)
                    is NetworkingEvent.AdvertisingFailed -> message(R.string.nearby_error_advertising)
                    else -> Unit
                }
            }
        }
    }

    fun onAction(action: NearbyAction) {
        when (action) {
            is NearbyAction.Connect -> connect(action.endpointId)
            is NearbyAction.CancelConnect -> cancel(action.endpointId)
            NearbyAction.Refresh -> refresh()
            NearbyAction.ToggleBlocked -> local.update { it.copy(blockedExpanded = !it.blockedExpanded) }
            NearbyAction.StartScanning -> startScanning()
            NearbyAction.RetryMesh -> launchMesh { mesh.restartAll() }
            is NearbyAction.PermissionChanged -> permission.value = action.status
        }
    }

    private fun connect(endpointId: String) {
        if (jobs[endpointId]?.isActive == true) return
        val peer = networking.discoveredPeers.value[endpointId]
        // Blocked devices are never connected from here (their rows offer no Connect).
        if (peer?.deviceId?.let { isBlocked(it) } == true) return
        attempts.update { it + (endpointId to ConnectUi.Requesting) }
        jobs[endpointId] = viewModelScope.launch {
            val outcome = try {
                withTimeoutOrNull(connectTimeoutMs) { awaitOutcome(endpointId) } ?: Outcome.TimedOut
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Outcome.Failed
            }
            when (outcome) {
                is Outcome.Connected -> {
                    attempts.update { it - endpointId }
                    if (isBlocked(outcome.deviceId)) {
                        // Never keep a link to a blocked device open: drop it, then say why no chat opened.
                        launchMesh(R.string.nearby_error_disconnect_blocked) { mesh.disconnect(outcome.deviceId) }
                        message(R.string.nearby_connect_blocked)
                    } else {
                        _events.send(NearbyEvent.OpenChat(outcome.deviceId))
                    }
                }
                Outcome.Failed -> attempts.update { it + (endpointId to ConnectUi.Failed) }
                // awaitOutcome only finishes on Connected or Failed; Handshaking cannot reach here.
                Outcome.Handshaking, Outcome.TimedOut -> {
                    // If the link came up but the key exchange never finished, drop it so "No response" is true.
                    dropHalfOpenLink(endpointId)
                    attempts.update { it + (endpointId to ConnectUi.TimedOut) }
                }
            }
            jobs.remove(endpointId)
        }
    }

    /** Subscribes to failure events before requesting, so a fast failure is never missed. */
    private suspend fun awaitOutcome(endpointId: String): Outcome = channelFlow {
        launch {
            networking.events
                .onSubscription {
                    if (endpointId !in networking.connectivity.value.connectedEndpointIds) {
                        withContext(mainDispatcher) { networking.requestConnection(endpointId) }
                    }
                }
                .first { it.isFailureFor(endpointId) }
            send(Outcome.Failed)
        }
        combine(networking.connectivity, networking.discoveredPeers) { link, peers -> progressOf(endpointId, link, peers) }
            .collect { step ->
                when (step) {
                    is Outcome.Connected -> send(step)
                    Outcome.Handshaking -> attempts.update { it + (endpointId to ConnectUi.Handshaking) }
                    else -> Unit
                }
            }
    }.first { it is Outcome.Connected || it == Outcome.Failed }

    /** Connected (device ID known), Handshaking (link up, ID unresolved), or null (still requesting). */
    private fun progressOf(endpointId: String, link: ConnectivityState, peers: Map<String, PeerEntity>): Outcome? {
        if (endpointId !in link.connectedEndpointIds) return null
        val deviceId = peers[endpointId]?.deviceId ?: networking.resolveDeviceId(endpointId)
        return if (deviceId != null) Outcome.Connected(deviceId) else Outcome.Handshaking
    }

    // TODO(P5-merge): NetworkingRepository cannot cancel an in-flight requestConnection, and
    //  disconnectFromEndpoint also drops the endpoint from discoveredPeers (NearbyService runs
    //  onDisconnected), so a cancelled or timed-out half-open row vanishes until it is rediscovered. Needed:
    //  `fun cancelConnection(endpointId: String)` that calls connectionsClient.disconnectFromEndpoint
    //  and clears the connected / endpoint-to-device maps but keeps the discovered PeerEntity.
    private fun cancel(endpointId: String) {
        jobs.remove(endpointId)?.cancel()
        attempts.update { it - endpointId }
        dropHalfOpenLink(endpointId)
    }

    /** Disconnects [endpointId] when its link is up but the handshake never told us the device ID. */
    private fun dropHalfOpenLink(endpointId: String) {
        val halfOpen = endpointId in networking.connectivity.value.connectedEndpointIds &&
            networking.discoveredPeers.value[endpointId]?.deviceId == null &&
            networking.resolveDeviceId(endpointId) == null
        if (halfOpen) networking.disconnectFromEndpoint(endpointId)
    }

    private fun refresh() {
        if (local.value.refreshing) return
        local.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            try {
                mesh.restartDiscovery()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message(R.string.nearby_error_refresh)
            } finally {
                local.update { it.copy(refreshing = false) }
            }
        }
    }

    private fun startScanning() {
        val status = mesh.status.value
        when {
            status.discoveryPaused -> mesh.setDiscoveryPaused(false)
            status.phase == MeshPhase.Running -> launchMesh { mesh.restartDiscovery() }
            else -> mesh.ensureStarted()
        }
    }

    private fun launchMesh(@StringRes onError: Int = R.string.nearby_error_refresh, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message(onError)
            }
        }
    }

    private fun isBlocked(deviceId: String): Boolean =
        networking.peerContacts.value[deviceId]?.visibility == PeerVisibility.BLOCKED

    private fun message(@StringRes res: Int) {
        _events.trySend(NearbyEvent.ShowMessage(UiText.Res(res)))
    }

    private sealed interface Outcome {
        data class Connected(val deviceId: String) : Outcome
        data object Handshaking : Outcome
        data object Failed : Outcome
        data object TimedOut : Outcome
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

private fun NetworkingEvent.isFailureFor(endpointId: String): Boolean = when (this) {
    is NetworkingEvent.ConnectionRequestFailed -> this.endpointId == endpointId
    is NetworkingEvent.ConnectionRejected -> this.endpointId == endpointId
    is NetworkingEvent.ConnectionError -> this.endpointId == endpointId
    else -> false
}
