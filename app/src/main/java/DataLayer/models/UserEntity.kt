// UserEntity - Room entity for registered users (table `users`).
// Created by Thanyani Nemukumbini.
// Date: 2025-08-17
package DataLayer

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * A local account stored in the `users` table.
 */
@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], name = "idx_users_username", unique = true)]
)
data class UserEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "username")
    val username: String,
    @ColumnInfo(name = "email")
    val email: String = "",
    @ColumnInfo(name = "password_hash")
    val passwordHash: String,
    @ColumnInfo(name = "profile_picture")
    val profilePicture: ByteArray? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "last_seen")
    val lastSeen: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "is_current", defaultValue = "0")
    val isCurrentUser: Boolean = false,
    @ColumnInfo(name = "device_info")
    val deviceInfo: String? = null
)
