// PendingBundleDao - Room access to the `dtn_pending` table.
package DataLayer.dao

import DataLayer.models.PendingBundleEntity
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingBundleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PendingBundleEntity)

    @Query("SELECT * FROM dtn_pending ORDER BY created_at ASC")
    suspend fun getAll(): List<PendingBundleEntity>

    @Query("DELETE FROM dtn_pending WHERE bundle_id = :bundleId")
    suspend fun delete(bundleId: String): Int

    @Query(
        """
        UPDATE dtn_pending
        SET attempted_peers = :attemptedPeersCsv, last_attempt_at = :lastAttemptAt, hop_count = :hopCount
        WHERE bundle_id = :bundleId
        """
    )
    suspend fun updateAttempt(bundleId: String, attemptedPeersCsv: String, lastAttemptAt: Long, hopCount: Int): Int

    @Query("DELETE FROM dtn_pending WHERE expiry_at < :now")
    suspend fun deleteExpired(now: Long): Int
}
