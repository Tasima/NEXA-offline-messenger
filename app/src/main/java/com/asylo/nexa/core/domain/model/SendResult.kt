// SendResult - Outcome of sending a text message.
package com.asylo.nexa.core.domain.model

sealed interface SendResult {
    /** Handed to the transport; [messageId] equals the DTN bundle id on both devices. */
    data class Sent(val messageId: String) : SendResult
    data class Failed(val reason: SendFailure) : SendResult
}

enum class SendFailure {
    NO_SESSION,
    PEER_BLOCKED,
    RECIPIENT_NOT_TRUSTED,
    NO_PEER_KEY,
    ENCRYPTION_UNAVAILABLE,
    UNKNOWN,
}
