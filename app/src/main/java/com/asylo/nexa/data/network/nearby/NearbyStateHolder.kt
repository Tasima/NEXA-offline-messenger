// NearbyStateHolder - Observable connectivity, events and key-change state published by NearbyService.
package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.NetworkingEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Kept apart from NearbyService (already over the 400-line limit). Holds no transport logic:
 * NearbyService pushes snapshots in, the UI reads the flows out.
 */
internal class NearbyStateHolder {

    private val _connectivity = MutableStateFlow(ConnectivityState())
    val connectivity: StateFlow<ConnectivityState> = _connectivity.asStateFlow()

    /** Buffered and non-suspending, so the Nearby callback threads never block on a slow collector. */
    private val _events = MutableSharedFlow<NetworkingEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<NetworkingEvent> = _events.asSharedFlow()

    private val _keyChangedPeers = MutableStateFlow<Set<String>>(emptySet())
    val keyChangedPeers: StateFlow<Set<String>> = _keyChangedPeers.asStateFlow()

    @Volatile private var lastPeerContactAt: Long? = null

    fun publish(
        isAdvertising: Boolean,
        isDiscovering: Boolean,
        advertisedName: String?,
        connectedEndpointIds: Set<String>,
        connectedDeviceIds: Set<String>,
        discoveredEndpointCount: Int,
    ) {
        _connectivity.value = ConnectivityState(
            isAdvertising = isAdvertising,
            isDiscovering = isDiscovering,
            advertisedName = advertisedName.takeIf { isAdvertising },
            connectedEndpointIds = connectedEndpointIds,
            connectedDeviceIds = connectedDeviceIds,
            discoveredEndpointCount = discoveredEndpointCount,
            lastPeerContactAt = lastPeerContactAt,
        )
    }

    /** Records a handshake or heartbeat; visible on the next [publish]. */
    fun markPeerContact(timestamp: Long) {
        lastPeerContactAt = timestamp
    }

    fun emit(event: NetworkingEvent) {
        _events.tryEmit(event)
    }

    fun markKeyChanged(deviceId: String) {
        _keyChangedPeers.update { it + deviceId }
        emit(NetworkingEvent.PeerKeyChanged(deviceId))
    }

    fun clearKeyChanged(deviceId: String) {
        _keyChangedPeers.update { it - deviceId }
    }

    /** Peer-specific state belongs to the previous owner. */
    fun resetForOwnerChange() {
        _keyChangedPeers.value = emptySet()
        lastPeerContactAt = null
        _connectivity.update { it.copy(lastPeerContactAt = null) }
    }
}
