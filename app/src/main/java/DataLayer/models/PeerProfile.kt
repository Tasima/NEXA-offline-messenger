// PeerProfile - Room entity storing peer profile and visibility (table `peers`).
// Created by Thanyani Nemukumbini.
// Date: 2025-08-18
package DataLayer

import DataLayer.models.PeerVisibility
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import java.security.MessageDigest

/**
 * Persisted profile for a peer device. Tracks both the transient endpoint it was last
 * seen on and the long lived metadata learned from nearby announcements.
 *
 * Rows are scoped per local account: the primary key is (owner_user_id, device_id), so two
 * accounts on the same phone keep separate records for the same peer.
 */
@Entity(
    tableName = "peers",
    primaryKeys = ["owner_user_id", "device_id"],
    indices = [
        Index(value = ["owner_user_id", "last_seen"], name = "idx_peers_owner_lookup"),
        Index(value = ["owner_user_id", "last_interaction"], name = "idx_peers_owner_interaction")
    ]
)
data class PeerProfile(
    @ColumnInfo(name = "device_id")
    val deviceId: String,
    @ColumnInfo(name = "display_name")
    val displayName: String?,
    @ColumnInfo(name = "last_endpoint")
    val lastEndpointId: String?,
    @ColumnInfo(name = "last_seen")
    val lastSeen: Long,
    @ColumnInfo(name = "visibility", defaultValue = "'OPEN'")
    val visibility: PeerVisibility,
    @ColumnInfo(name = "handshake_ts")
    val handshakeTimestamp: Long?,
    @ColumnInfo(name = "public_key")
    val publicKey: ByteArray?,
    @ColumnInfo(name = "service_id")
    val serviceId: String?,
    @ColumnInfo(name = "identity_hash")
    val identityHash: String?,
    @ColumnInfo(name = "owner_user_id")
    val ownerUserId: String,
    @ColumnInfo(name = "last_interaction", defaultValue = "0")
    val lastInteraction: Long,
    @ColumnInfo(name = "last_relay_attempt", defaultValue = "0")
    val lastRelayAttempt: Long
) {
    companion object {
        fun computeIdentityFingerprint(
            displayName: String?,
            serviceId: String?,
            publicKey: ByteArray?
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val separator = "|".toByteArray(Charsets.UTF_8)

            digest.update((displayName ?: "").toByteArray(Charsets.UTF_8))
            digest.update(separator)
            digest.update((serviceId ?: "").toByteArray(Charsets.UTF_8))
            digest.update(separator)
            publicKey?.let { digest.update(it) }

            return digest.digest().joinToString(separator = "") { byte ->
                ((byte.toInt() and 0xFF) + 0x100).toString(16).substring(1)
            }
        }
    }
}
