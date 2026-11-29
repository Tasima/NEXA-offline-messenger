// ConversationModels - Read models for conversations, decoupled from storage entities.
package com.asylo.nexa.core.domain.model

/** One message in a conversation, ready for display (body already decoded). */
data class ConversationMessage(
    val id: String,
    val peerDeviceId: String,
    /** Decoded UTF-8 text, or null when the payload type isn't text. */
    val body: String?,
    val timestampMillis: Long,
    val isOutgoing: Boolean,
    /** Null for incoming messages. */
    val delivery: DeliveryState?,
    /** End of the 1h relay window while the message is still queued or forwarded. */
    val relayWindowEndsAt: Long?,
)

/** The newest message exchanged with one peer, for the conversation list. */
data class ConversationSummary(
    val peerDeviceId: String,
    val lastBody: String?,
    val lastAt: Long,
    val lastIsOutgoing: Boolean,
    val lastDelivery: DeliveryState?,
)
