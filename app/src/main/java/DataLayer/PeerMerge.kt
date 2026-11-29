// PeerMerge - Merges a partial peer update into the stored peer row.
package DataLayer

import DataLayer.models.PeerVisibility

/**
 * A partial update to a peer row. A null field means "not known by this caller" and never
 * erases what is already stored.
 */
data class PeerPatch(
    val ownerUserId: String,
    val deviceId: String,
    val displayName: String? = null,
    val lastEndpointId: String? = null,
    val lastSeen: Long = System.currentTimeMillis(),
    /** null keeps the stored visibility (new rows start OPEN). */
    val visibility: PeerVisibility? = null,
    val publicKey: ByteArray? = null,
    val handshakeTimestamp: Long? = null,
    val serviceId: String? = null,
    val identityHash: String? = null,
    val lastRelayAttempt: Long? = null
)

object PeerMerge {

    /**
     * Applies [patch] on top of [existing]. With no existing row the result is exactly what the
     * old full-row REPLACE wrote, so first sightings are unchanged.
     */
    fun merge(existing: PeerProfile?, patch: PeerPatch): PeerProfile {
        val displayName = patch.displayName?.takeIf { it.isNotBlank() } ?: existing?.displayName
        val serviceId = patch.serviceId?.takeIf { it.isNotBlank() } ?: existing?.serviceId
        val publicKey = patch.publicKey ?: existing?.publicKey
        val patchInteraction = patch.handshakeTimestamp?.let { maxOf(patch.lastSeen, it) } ?: patch.lastSeen

        val identityHash = when {
            patch.identityHash != null -> patch.identityHash
            patch.publicKey != null || !patch.serviceId.isNullOrBlank() ->
                PeerProfile.computeIdentityFingerprint(displayName, serviceId, publicKey)
            existing?.identityHash != null -> existing.identityHash
            publicKey != null || !serviceId.isNullOrBlank() || !displayName.isNullOrBlank() ->
                PeerProfile.computeIdentityFingerprint(displayName, serviceId, publicKey)
            else -> null
        }

        return PeerProfile(
            deviceId = patch.deviceId,
            displayName = displayName,
            lastEndpointId = patch.lastEndpointId ?: existing?.lastEndpointId,
            lastSeen = maxOf(existing?.lastSeen ?: 0L, patch.lastSeen),
            visibility = patch.visibility ?: existing?.visibility ?: PeerVisibility.OPEN,
            handshakeTimestamp = patch.handshakeTimestamp ?: existing?.handshakeTimestamp,
            publicKey = publicKey,
            serviceId = serviceId,
            identityHash = identityHash,
            ownerUserId = patch.ownerUserId,
            lastInteraction = maxOf(existing?.lastInteraction ?: 0L, patchInteraction),
            lastRelayAttempt = patch.lastRelayAttempt ?: existing?.lastRelayAttempt ?: 0L
        )
    }
}
