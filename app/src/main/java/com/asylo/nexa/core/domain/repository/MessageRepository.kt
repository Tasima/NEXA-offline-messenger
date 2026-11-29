// MessageRepository - Stored conversation history, scoped to the owning local user.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.StoredMessageEntity

interface MessageRepository {
    suspend fun saveMessage(message: StoredMessageEntity, ownerUserId: String): Boolean

    suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int? = null
    ): List<StoredMessageEntity>

    suspend fun cleanupConversationCache(ownerUserId: String, localDeviceId: String)
}
