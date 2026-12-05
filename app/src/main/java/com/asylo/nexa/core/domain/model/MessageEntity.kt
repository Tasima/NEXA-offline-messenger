// MessageEntity - A chat message in memory (MessageCenter events); StoredMessageEntity is the stored `messages` row.
// Created by Thanyani Nemukumbini.
// Date: 2025-08-17
package com.asylo.nexa.core.domain.model

/**
 * Message:
 * - Includes an id for de-duplication
 * - Includes a timestamp for ordering.
 * - Sender and receiver IDs are used for retrying and display
 */



/*
 * - MESSAGE JSON FORMAT
 * messageID: UUID
 * type: String
 * senderID: UUID
 * receiverID: UUID
 * content: ByteArray
 * timestamp: Long
 */
data class MessageEntity(
    var messageID: String,   // Unique ID to detect duplicates
    var senderID: String, //"Me or device nickname should be used when displaying"
    var receiverID: String, //"Peer or device nickname should be used when displaying"

    var payloadType: Int,
    var content: ByteArray?,
    var timestamp: Long = System.currentTimeMillis()  // For ordering / display (time of sending)
){

    override fun equals(other: Any?): Boolean {
        return messageID == (other as MessageEntity).messageID
    }

    override fun toString(): String {
        return content.toString()
    }

    override fun hashCode(): Int {
        return super.hashCode()
    }
}
