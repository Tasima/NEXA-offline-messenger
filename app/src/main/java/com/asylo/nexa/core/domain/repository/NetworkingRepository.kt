// NetworkingRepository - Peer discovery and connectivity, independent of the transport (Nearby today).
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import kotlinx.coroutines.flow.StateFlow

interface NetworkingRepository {
    /** Known peer profiles for the active user, keyed by device id. */
    val peerContacts: StateFlow<Map<String, PeerProfile>>

    /** Transport endpoints currently in range, keyed by endpoint id. */
    val discoveredPeers: StateFlow<Map<String, PeerEntity>>

    fun startAdvertising(
        deviceName: String,
        onSuccess: (() -> Unit)? = null,
        onFailure: ((Exception) -> Unit)? = null
    )

    fun stopAdvertising()
    fun refreshLocalDisplayName()

    fun startDiscovery(
        onSuccess: (() -> Unit)? = null,
        onFailure: ((Exception) -> Unit)? = null
    )

    fun stopDiscovery()

    /** Requests a connection, advertising this device under its default name. */
    fun requestConnection(endpointId: String)
    fun disconnectFromEndpoint(endpointId: String)
    suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long = 7_000L): Boolean

    fun isDeviceConnected(deviceId: String): Boolean
    fun isEndpointConnected(endpointId: String): Boolean
    fun getConnectedDeviceIds(): List<String>
    fun resolveDeviceId(endpointId: String): String?
    fun resolveEndpoint(deviceId: String): String?

    fun shutdown()
}
