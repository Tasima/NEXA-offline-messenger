// StoredMessageEntity - Room entity for chat history (table `messages`).
// Created by Thanyani Nemukumbini.
// Date: 2025-08-19
package DataLayer.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["sender_id", "receiver_id", "timestamp"], name = "idx_messages_conversation"),
        Index(
            value = ["owner_user_id", "sender_id", "receiver_id", "timestamp"],
            name = "idx_messages_owner_scope"
        )
    ]
)
data class StoredMessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "message_id")
    val messageId: String,
    @ColumnInfo(name = "sender_id")
    val senderId: String,
    @ColumnInfo(name = "receiver_id")
    val receiverId: String,
    @ColumnInfo(name = "payload_type")
    val payloadType: Int,
    @ColumnInfo(name = "content")
    val content: ByteArray,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    @ColumnInfo(name = "is_local")
    val isSentByLocalDevice: Boolean,
    @ColumnInfo(name = "owner_user_id")
    val ownerUserId: String
)
