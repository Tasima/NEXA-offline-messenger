// ConnectivityState - Live view of the local mesh link state.
package com.asylo.nexa.core.domain.model

data class ConnectivityState(
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val advertisedName: String? = null,
    val connectedEndpointIds: Set<String> = emptySet(),
    val connectedDeviceIds: Set<String> = emptySet(),
    val discoveredEndpointCount: Int = 0,
    /** Last handshake or heartbeat from any peer of the active owner. */
    val lastPeerContactAt: Long? = null,
)

/** One-shot transport events the UI may surface (replaces data-layer toasts). */
sealed interface NetworkingEvent {
    data class DiscoveryFailed(val reason: String?) : NetworkingEvent
    data class AdvertisingFailed(val reason: String?) : NetworkingEvent
    data class ConnectionRequestSent(val endpointId: String, val label: String) : NetworkingEvent
    data class ConnectionRequestFailed(val endpointId: String, val label: String, val reason: String?) : NetworkingEvent
    data class ConnectionRejected(val endpointId: String) : NetworkingEvent
    data class ConnectionError(val endpointId: String) : NetworkingEvent
    data class PeerKeyChanged(val deviceId: String) : NetworkingEvent
}
