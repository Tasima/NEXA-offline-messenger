// DeliveryMapper - Pure mapping from stored messages and DTN states to domain read models.
package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.OutboundBundleInfo
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.data.network.dtn.DTNConfig
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw

object DeliveryMapper {

    /** Payload types stored for text: 0 = outgoing (app), 1 = DTNConfig.TYPE_P2P_MESSAGE (incoming). */
    private val TEXT_PAYLOAD_TYPES = setOf(0, DTNConfig.TYPE_P2P_MESSAGE)

    /** Honest outgoing state; a missing entry (e.g. after a restart) is UNKNOWN. */
    fun deliveryState(state: DTNMessageState?): DeliveryState = when (state) {
        DTNMessageState.PENDING, DTNMessageState.IN_TRANSIT -> DeliveryState.QUEUED
        DTNMessageState.IN_MESH -> DeliveryState.FORWARDED
        DTNMessageState.DELIVERED -> DeliveryState.DELIVERED
        DTNMessageState.EXPIRED -> DeliveryState.EXPIRED
        DTNMessageState.FAILED -> DeliveryState.FAILED
        null -> DeliveryState.UNKNOWN
    }

    /**
     * End of the store-and-forward window, only while the message may still move. DTN drops a
     * bundle once it is older than the TTL; an outgoing message is stored with its bundle's
     * creation time ([MessagingEngine]), so this is the real window.
     */
    fun relayWindowEndsAt(timestampMillis: Long, delivery: DeliveryState?): Long? = when (delivery) {
        DeliveryState.QUEUED, DeliveryState.FORWARDED -> timestampMillis + DTNConfig.STORE_AND_FORWARD_TTL_MS
        else -> null
    }

    /** True while the relay window is open, i.e. DTN keeps retrying. */
    fun isRetrying(relayWindowEndsAt: Long?, nowMillis: Long): Boolean =
        relayWindowEndsAt != null && nowMillis < relayWindowEndsAt

    fun decodeBody(message: StoredMessageEntity): String? {
        if (message.payloadType !in TEXT_PAYLOAD_TYPES) return null
        return runCatching { String(message.content, Charsets.UTF_8) }.getOrNull()
    }

    fun peerOf(message: StoredMessageEntity, localDeviceId: String): String =
        if (message.senderId == localDeviceId) message.receiverId else message.senderId

    fun toConversationMessage(
        message: StoredMessageEntity,
        localDeviceId: String,
        statuses: Map<String, DTNMessageState>,
    ): ConversationMessage {
        val outgoing = message.isSentByLocalDevice || message.senderId == localDeviceId
        val delivery = if (outgoing) deliveryState(statuses[message.messageId]) else null
        return ConversationMessage(
            id = message.messageId,
            peerDeviceId = peerOf(message, localDeviceId),
            body = decodeBody(message),
            timestampMillis = message.timestamp,
            isOutgoing = outgoing,
            delivery = delivery,
            relayWindowEndsAt = relayWindowEndsAt(message.timestamp, delivery),
        )
    }

    fun toSummary(
        message: StoredMessageEntity,
        localDeviceId: String,
        statuses: Map<String, DTNMessageState>,
    ): ConversationSummary {
        val mapped = toConversationMessage(message, localDeviceId, statuses)
        return ConversationSummary(
            peerDeviceId = mapped.peerDeviceId,
            lastBody = mapped.body,
            lastAt = mapped.timestampMillis,
            lastIsOutgoing = mapped.isOutgoing,
            lastDelivery = mapped.delivery,
            lastRelayWindowEndsAt = mapped.relayWindowEndsAt,
        )
    }

    /**
     * DTN counts every bundle whose source is this device as its own, but every account on the
     * phone shares the device ID. Only bundles in [ownMessageIds] (outgoing messages stored for the
     * signed-in account) stay under `own`; any other bundle only adds to `carryingForOthers`.
     */
    fun toRelayQueue(raw: RelayQueueSnapshotRaw, ownMessageIds: Set<String>): RelayQueueSnapshot {
        val (own, foreign) = raw.own.partition { it.bundleId in ownMessageIds }
        return RelayQueueSnapshot(
            own = own.map { bundle ->
                OutboundBundleInfo(
                    bundleId = bundle.bundleId,
                    destinationId = bundle.destinationId,
                    createdAt = bundle.createdAt,
                    relayWindowEndsAt = bundle.createdAt + DTNConfig.STORE_AND_FORWARD_TTL_MS,
                    state = deliveryState(bundle.state),
                    attemptedPeerCount = bundle.attemptedPeerCount,
                )
            },
            carryingForOthers = raw.carryingForOthers + foreign.size,
        )
    }
}
