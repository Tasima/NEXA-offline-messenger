// ConversationStore - Testability seam over stored message history.
package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.MessageEntity
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.domain.repository.MessageRepository
import kotlinx.coroutines.flow.SharedFlow

interface ConversationStore {
    /** Newest [limit] messages with the peer, oldest first (all when [limit] is null). */
    suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int?,
    ): List<StoredMessageEntity>

    suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity>

    /** ID to send time of the messages [ownerUserId] sent at or after [sinceMillis] (= its bundle IDs). */
    suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long): Map<String, Long>
}

class RepositoryConversationStore(private val messages: MessageRepository) : ConversationStore {
    override suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int?,
    ): List<StoredMessageEntity> = messages.getConversationMessages(localDeviceId, peerDeviceId, ownerUserId, limit)

    override suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity> =
        messages.getLatestMessagesByPeer(localDeviceId, ownerUserId)

    override suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long): Map<String, Long> =
        messages.getOutgoingMessageTimes(localDeviceId, ownerUserId, sinceMillis)
}

/**
 * Per-owner persistence and incoming-message hook (implemented by [MessageCenter]). Exactly one is
 * attached to the shared handler at a time; [detach] releases the handler callback on sign-out.
 */
interface OwnerMessageCenter {
    /** Stored messages (incoming and outgoing) after they were persisted. */
    val messageEvents: SharedFlow<MessageEntity>

    /** Persists an outgoing message and returns once it is stored. */
    suspend fun saveOutgoingMessage(
        messageId: String,
        receiverId: String,
        payloadType: Int,
        content: ByteArray,
        timestamp: Long,
    ): Boolean

    fun detach()
}
