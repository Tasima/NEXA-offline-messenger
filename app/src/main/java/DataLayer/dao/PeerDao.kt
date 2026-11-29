// PeerDao - Room access to the `peers` table (rows scoped by owner_user_id).
package DataLayer.dao

import DataLayer.PeerMerge
import DataLayer.PeerPatch
import DataLayer.PeerProfile
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
abstract class PeerDao {

    /** Inserts or updates the whole row for (owner, device). */
    @Upsert
    abstract suspend fun upsert(peer: PeerProfile)

    /**
     * Reads the stored row, merges [patch] into it and writes it back in one transaction, so
     * concurrent partial writes (Home screen tap vs. handshake) can't wipe each other's fields.
     */
    @Transaction
    open suspend fun mergeUpsert(patch: PeerPatch): PeerProfile =
        PeerMerge.merge(get(patch.ownerUserId, patch.deviceId), patch).also { upsert(it) }

    @Query("SELECT * FROM peers WHERE owner_user_id = :ownerUserId AND device_id = :deviceId LIMIT 1")
    abstract suspend fun get(ownerUserId: String, deviceId: String): PeerProfile?

    @Query("SELECT * FROM peers WHERE owner_user_id = :ownerUserId ORDER BY last_interaction DESC")
    abstract suspend fun getAllForOwner(ownerUserId: String): List<PeerProfile>

    /** Keeps the [maxCount] most recently interacted peers for the owner and deletes the rest. */
    @Query(
        """
        DELETE FROM peers
        WHERE owner_user_id = :ownerUserId
          AND device_id NOT IN (
            SELECT device_id FROM peers
            WHERE owner_user_id = :ownerUserId
            ORDER BY last_interaction DESC
            LIMIT :maxCount
          )
        """
    )
    abstract suspend fun pruneForOwner(ownerUserId: String, maxCount: Int): Int
}
