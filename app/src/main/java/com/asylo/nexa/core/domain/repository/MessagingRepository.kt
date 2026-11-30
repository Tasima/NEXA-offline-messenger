// MessagingRepository - One-to-one text messaging for the signed-in account.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.SendResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

interface MessagingRepository {
    /** Emits the peer device id whenever a message to or from that peer is stored. */
    val conversationChanges: SharedFlow<String>

    /** The newest [limit] messages with [peerDeviceId], oldest first, with live delivery states. */
    fun observeConversation(peerDeviceId: String, limit: Int = 200): Flow<List<ConversationMessage>>

    /** The newest message per peer, newest conversation first. */
    fun observeConversationSummaries(): Flow<List<ConversationSummary>>

    /** This device's own queued bundles plus a count of bundles carried for others. */
    val relayQueue: Flow<RelayQueueSnapshot>

    suspend fun sendText(peerDeviceId: String, text: String): SendResult
}
