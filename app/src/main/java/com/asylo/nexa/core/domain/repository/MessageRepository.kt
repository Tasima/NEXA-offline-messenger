// MessageRepository - Stored conversation history, scoped to the owning local user.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.StoredMessageEntity

interface MessageRepository {
    suspend fun saveMessage(message: StoredMessageEntity, ownerUserId: String): Boolean

    /**
     * Messages between this device and [peerDeviceId], oldest first. With a [limit], returns the
     * newest [limit] messages (still in ascending order).
     */
    suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int? = null
    ): List<StoredMessageEntity>

    /** The newest text message (payload type 0 or 1) per peer, newest first; one row per peer. */
    suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity>

    /** ID to send time of every message [ownerUserId] sent from [localDeviceId] at or after [sinceMillis]. */
    suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long): Map<String, Long>

    suspend fun cleanupConversationCache(ownerUserId: String, localDeviceId: String)
}
