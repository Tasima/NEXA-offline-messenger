// UserDao - Room access to the `users` table.
package DataLayer.dao

import DataLayer.UserEntity
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

/** Username and profile JSON of the current user, without the profile picture BLOB. */
data class UserDisplayNameRow(
    @ColumnInfo(name = "username") val username: String,
    @ColumnInfo(name = "device_info") val deviceInfo: String?
)

enum class RegisterOutcome { CREATED, USERNAME_TAKEN, FAILED }

@Dao
abstract class UserDao {

    /** Returns the new rowid, or -1 when the id or username already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(user: UserEntity): Long

    /** Throws SQLiteConstraintException if the new username belongs to another user. */
    @Update
    abstract suspend fun update(user: UserEntity): Int

    @Query("UPDATE users SET is_current = 0")
    abstract suspend fun clearCurrent()

    @Query("UPDATE users SET is_current = 1, last_seen = :timestamp WHERE id = :userId")
    protected abstract suspend fun setCurrent(userId: String, timestamp: Long): Int

    /** Makes [userId] the only current user and stamps its last_seen, atomically. */
    @Transaction
    open suspend fun markCurrent(userId: String, timestamp: Long): Boolean {
        clearCurrent()
        return setCurrent(userId, timestamp) > 0
    }

    /** Inserts [user] and makes it the current account in one transaction. */
    @Transaction
    open suspend fun registerAndMarkCurrent(user: UserEntity): RegisterOutcome {
        if (findByUsername(user.username) != null) return RegisterOutcome.USERNAME_TAKEN
        if (insert(user) == -1L) {
            return if (findByUsername(user.username) != null) RegisterOutcome.USERNAME_TAKEN else RegisterOutcome.FAILED
        }
        markCurrent(user.id, user.lastSeen)
        return RegisterOutcome.CREATED
    }

    /** Changes only the password hash (doesn't rewrite the profile picture). */
    @Query("UPDATE users SET password_hash = :passwordHash, last_seen = :timestamp WHERE id = :userId")
    abstract suspend fun updatePassword(userId: String, passwordHash: String, timestamp: Long): Int

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    abstract suspend fun findByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    abstract suspend fun findById(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE is_current = 1 ORDER BY last_seen DESC LIMIT 1")
    abstract suspend fun getCurrent(): UserEntity?

    /** Owner lookup that never loads the profile picture. */
    @Query("SELECT id FROM users WHERE is_current = 1 ORDER BY last_seen DESC LIMIT 1")
    abstract suspend fun getCurrentUserId(): String?

    /** Display-name lookup that never loads the profile picture. */
    @Query("SELECT username, device_info FROM users WHERE is_current = 1 ORDER BY last_seen DESC LIMIT 1")
    abstract suspend fun getCurrentUserDisplayRow(): UserDisplayNameRow?
}
