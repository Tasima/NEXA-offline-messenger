// MessageDao - Room access to the `messages` table.
package DataLayer.dao

import DataLayer.models.StoredMessageEntity
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: StoredMessageEntity): Long

    /**
     * Messages between the local device and a peer, oldest first.
     * Pass -1 as [limit] for no limit (SQLite treats a negative LIMIT as unbounded).
     */
    @Query(
        """
        SELECT * FROM messages
        WHERE owner_user_id = :ownerUserId
          AND ((sender_id = :localDeviceId AND receiver_id = :peerDeviceId)
            OR (sender_id = :peerDeviceId AND receiver_id = :localDeviceId))
        ORDER BY timestamp ASC
        LIMIT :limit
        """
    )
    suspend fun getConversation(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int
    ): List<StoredMessageEntity>

    /**
     * The newest message of every conversation the local device has with a peer, one row per
     * peer. Ties on timestamp are broken by message_id so the result is deterministic. Uses a
     * correlated subquery rather than window functions, which SQLite on API 24 doesn't support.
     */
    @Query(
        """
        SELECT m.* FROM messages AS m
        WHERE m.owner_user_id = :ownerUserId
          AND (m.sender_id = :localDeviceId OR m.receiver_id = :localDeviceId)
          AND m.message_id = (
            SELECT m2.message_id FROM messages AS m2
            WHERE m2.owner_user_id = m.owner_user_id
              AND ((m2.sender_id = :localDeviceId
                    AND m2.receiver_id = CASE WHEN m.sender_id = :localDeviceId THEN m.receiver_id ELSE m.sender_id END)
                OR (m2.receiver_id = :localDeviceId
                    AND m2.sender_id = CASE WHEN m.sender_id = :localDeviceId THEN m.receiver_id ELSE m.sender_id END))
            ORDER BY m2.timestamp DESC, m2.message_id DESC
            LIMIT 1
          )
        """
    )
    suspend fun getLatestPerConversation(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity>

    /**
     * Keeps the [keep] newest owner messages that involve the local device and deletes every
     * other message for that owner (including ones that don't involve the local device).
     */
    @Query(
        """
        DELETE FROM messages
        WHERE owner_user_id = :ownerUserId
          AND message_id NOT IN (
            SELECT message_id FROM messages
            WHERE owner_user_id = :ownerUserId
              AND (sender_id = :localDeviceId OR receiver_id = :localDeviceId)
            ORDER BY timestamp DESC
            LIMIT :keep
          )
        """
    )
    suspend fun pruneForOwner(ownerUserId: String, localDeviceId: String, keep: Int): Int
}
