// NetworkingRepository - Peer discovery and connectivity, independent of the transport (Nearby today).
package com.asylo.nexa.core.domain.repository

import androidx.annotation.MainThread
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface NetworkingRepository {
    /** Known peer profiles for the active user, keyed by device id. */
    val peerContacts: StateFlow<Map<String, PeerProfile>>

    /** Transport endpoints currently in range, keyed by endpoint id. */
    val discoveredPeers: StateFlow<Map<String, PeerEntity>>

    /** Advertising, discovery and connection state, published at every transition. */
    val connectivity: StateFlow<ConnectivityState>

    /** One-shot transport events (failures, rejected connections, key changes). */
    val events: SharedFlow<NetworkingEvent>

    /** Device ids whose public key changed since they were last verified (in memory only). */
    val keyChangedPeers: StateFlow<Set<String>>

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

    /**
     * Withdraws a pending connection request to [endpointId] or drops its link, and forgets the
     * link (connected endpoints and the endpoint-to-device mapping). Unlike [disconnectFromEndpoint]
     * the endpoint stays in [discoveredPeers], so a cancelled or timed-out row stays listed.
     */
    @MainThread
    fun cancelConnection(endpointId: String)
    suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long = 7_000L): Boolean

    fun isDeviceConnected(deviceId: String): Boolean
    fun isEndpointConnected(endpointId: String): Boolean
    fun getConnectedDeviceIds(): List<String>
    fun resolveDeviceId(endpointId: String): String?
    fun resolveEndpoint(deviceId: String): String?

    /**
     * Persists [visibility] for the active owner's peer, keeping every other stored field.
     * TRUSTED is refused (null): trust must pin the compared key, so it goes through [trustPeerKey].
     */
    suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile?

    /**
     * Trusts the active owner's peer for exactly the key whose fingerprint the person compared:
     * the row becomes TRUSTED and stores that key in one write (and leaves `keyChangedPeers`).
     * Returns null, keeping nothing trusted, when the key NEXA encrypts to no longer has
     * [comparedKey]'s fingerprint, or changes while saving.
     *
     * The default refuses: an implementation that cannot pin the key must never trust.
     */
    suspend fun trustPeerKey(deviceId: String, comparedKey: KeyFingerprint): PeerProfile? = null

    /** Drops every connection but keeps the service usable (unlike [shutdown]). */
    fun disconnectAll()

    /** Swaps the peer catalog to [ownerId]'s peers (empty when signed out). */
    suspend fun onActiveOwnerChanged(ownerId: String?)

    /** Permanent teardown for process exit: the instance cannot be restarted afterwards. */
    fun shutdown()
}
