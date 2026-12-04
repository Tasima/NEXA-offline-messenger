// MessagingFakes - In-memory fakes for the MessagingEngine seams (no libsodium, no Android).
package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.MessageEntity
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.domain.util.PeerKeyRules
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeOwnerCenter(val owner: String) : OwnerMessageCenter {
    override val messageEvents = MutableSharedFlow<MessageEntity>(extraBufferCapacity = 16)
    val saved = mutableListOf<StoredMessageEntity>()
    var detachCount = 0

    override suspend fun saveOutgoingMessage(
        messageId: String,
        receiverId: String,
        payloadType: Int,
        content: ByteArray,
        timestamp: Long,
    ): Boolean {
        saved += StoredMessageEntity(messageId, LOCAL_DEVICE, receiverId, payloadType, content, timestamp, true, owner)
        return true
    }

    override fun detach() {
        detachCount++
    }
}

class FakeConversationStore : ConversationStore {
    val messages = mutableListOf<StoredMessageEntity>()
    var lastLimit: Int? = -1

    override suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int?,
    ): List<StoredMessageEntity> {
        lastLimit = limit
        return messages.filter {
            it.ownerUserId == ownerUserId &&
                (it.senderId == peerDeviceId || it.receiverId == peerDeviceId)
        }.sortedBy { it.timestamp }
    }

    override suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity> =
        messages.filter { it.ownerUserId == ownerUserId }
            .groupBy { if (it.senderId == localDeviceId) it.receiverId else it.senderId }
            .map { (_, rows) -> rows.maxBy { it.timestamp } }

    /** Owners whose sent-message lookup was made; [outgoingFailure] makes it throw. */
    val outgoingLookups = mutableListOf<Pair<String, Long>>()
    var outgoingFailure: Exception? = null

    override suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long): Map<String, Long> {
        outgoingLookups += ownerUserId to sinceMillis
        outgoingFailure?.let { throw it }
        return messages.filter { it.ownerUserId == ownerUserId && it.senderId == localDeviceId && it.timestamp >= sinceMillis }
            .associate { it.messageId to it.timestamp }
    }
}

class FakeTransport : OutboundTransport {
    /** Id returned by the next send; null simulates a transport/encryption failure. */
    var nextBundleId: String? = "bundle-1"
    /** When set, the returned bundle is immediately marked with this state (DTN policy backstop). */
    var stateOnSend: DTNMessageState? = null
    val sentOpen = mutableListOf<Pair<String, ByteArray>>()
    val sentSigned = mutableListOf<Pair<String, ByteArray>>()
    /** The key each signed send was handed to encrypt to, sent or refused. */
    val signedKeys = mutableListOf<ByteArray>()
    /**
     * The key store's key for the peer at send time. As EnhancedMsgHandler (signedSendKey), a signed
     * send is refused (null, nothing sent) unless the store still holds the key it was handed.
     * Null (the default) skips that check.
     */
    var storeKey: (() -> ByteArray?)? = null
    /** Every bundle that went out, open or signed, in order. */
    val sent = mutableListOf<String>()
    var snapshot = RelayQueueSnapshotRaw()

    override val deliveryStatus = MutableStateFlow<Map<String, DTNMessageState>>(emptyMap())

    override suspend fun sendOpen(peerDeviceId: String, bytes: ByteArray): String? {
        sentOpen += peerDeviceId to bytes
        return finish()
    }

    override suspend fun sendSigned(peerDeviceId: String, bytes: ByteArray, peerPublicKey: ByteArray): String? {
        signedKeys += peerPublicKey
        val store = storeKey
        if (store != null && !PeerKeyRules.isTrustedKeyCurrent(peerPublicKey, store())) return null
        sentSigned += peerDeviceId to bytes
        return finish()
    }

    private fun finish(): String? {
        val id = nextBundleId ?: return null
        sent += id
        stateOnSend?.let { state -> deliveryStatus.value = deliveryStatus.value + (id to state) }
        return id
    }

    override fun relayQueueSnapshot(): RelayQueueSnapshotRaw = snapshot
}

const val LOCAL_DEVICE = "local-device"
const val PEER = "peer-device"

fun stored(
    id: String,
    sender: String,
    receiver: String,
    body: String,
    timestamp: Long,
    payloadType: Int,
    owner: String = "u1",
) = StoredMessageEntity(
    messageId = id,
    senderId = sender,
    receiverId = receiver,
    payloadType = payloadType,
    content = body.toByteArray(Charsets.UTF_8),
    timestamp = timestamp,
    isSentByLocalDevice = sender == LOCAL_DEVICE,
    ownerUserId = owner,
)
