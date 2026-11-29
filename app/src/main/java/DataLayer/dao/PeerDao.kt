// PeerDao - Room access to the `peers` table (rows scoped by owner_user_id).
package DataLayer.dao

import DataLayer.PeerProfile
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
abstract class PeerDao {

    /** Overwrites the whole row for (owner, device). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertReplace(peer: PeerProfile)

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
