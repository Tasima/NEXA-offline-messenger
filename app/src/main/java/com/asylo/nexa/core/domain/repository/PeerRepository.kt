// PeerRepository - Persisted peer profiles, scoped to the owning local user.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility

interface PeerRepository {
    suspend fun upsertPeerProfile(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        lastSeen: Long = System.currentTimeMillis(),
        visibility: PeerVisibility = PeerVisibility.OPEN,
        publicKey: ByteArray? = null,
        handshakeTimestamp: Long? = null,
        serviceId: String? = null,
        identityHash: String? = null,
        ownerUserId: String,
        lastRelayAttempt: Long? = null
    )

    suspend fun markPeerTrusted(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        publicKey: ByteArray?,
        serviceId: String?,
        ownerUserId: String
    ): PeerProfile

    suspend fun getPeerProfile(deviceId: String, ownerUserId: String): PeerProfile?
    suspend fun getPeerProfiles(ownerUserId: String): List<PeerProfile>
    suspend fun getTrustedPeers(ownerUserId: String): List<PeerProfile>
    suspend fun cleanupOldPeers(ownerUserId: String, maxCount: Int = 100)
}
