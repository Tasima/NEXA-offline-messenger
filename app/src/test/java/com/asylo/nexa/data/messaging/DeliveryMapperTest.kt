package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.data.network.dtn.DTNConfig
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.OutboundBundleRaw
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryMapperTest {

    @Test
    fun deliveryState_mapsEveryDtnState() {
        assertEquals(DeliveryState.QUEUED, DeliveryMapper.deliveryState(DTNMessageState.PENDING))
        assertEquals(DeliveryState.QUEUED, DeliveryMapper.deliveryState(DTNMessageState.IN_TRANSIT))
        assertEquals(DeliveryState.FORWARDED, DeliveryMapper.deliveryState(DTNMessageState.IN_MESH))
        assertEquals(DeliveryState.DELIVERED, DeliveryMapper.deliveryState(DTNMessageState.DELIVERED))
        assertEquals(DeliveryState.EXPIRED, DeliveryMapper.deliveryState(DTNMessageState.EXPIRED))
        assertEquals(DeliveryState.FAILED, DeliveryMapper.deliveryState(DTNMessageState.FAILED))
        assertEquals(DeliveryState.UNKNOWN, DeliveryMapper.deliveryState(null))
    }

    @Test
    fun relayWindow_onlyForQueuedAndForwarded() {
        val ttl = DTNConfig.STORE_AND_FORWARD_TTL_MS
        assertEquals(1_000 + ttl, DeliveryMapper.relayWindowEndsAt(1_000, DeliveryState.QUEUED))
        assertEquals(1_000 + ttl, DeliveryMapper.relayWindowEndsAt(1_000, DeliveryState.FORWARDED))
        assertNull(DeliveryMapper.relayWindowEndsAt(1_000, DeliveryState.DELIVERED))
        assertNull(DeliveryMapper.relayWindowEndsAt(1_000, DeliveryState.EXPIRED))
        assertNull(DeliveryMapper.relayWindowEndsAt(1_000, DeliveryState.UNKNOWN))
        assertNull(DeliveryMapper.relayWindowEndsAt(1_000, null))
    }

    @Test
    fun isRetrying_whileWindowOpen() {
        assertTrue(DeliveryMapper.isRetrying(2_000, 1_999))
        assertFalse(DeliveryMapper.isRetrying(2_000, 2_000))
        assertFalse(DeliveryMapper.isRetrying(null, 0))
    }

    @Test
    fun outgoing_usesStatusOfItsOwnId_incomingHasNoDelivery() {
        val out = stored("b1", LOCAL_DEVICE, PEER, "hi", 10, payloadType = 0)
        val inc = stored("b2", PEER, LOCAL_DEVICE, "yo", 20, payloadType = DTNConfig.TYPE_P2P_MESSAGE)
        val statuses = mapOf("b1" to DTNMessageState.IN_MESH, "b2" to DTNMessageState.DELIVERED)

        val mappedOut = DeliveryMapper.toConversationMessage(out, LOCAL_DEVICE, statuses)
        assertTrue(mappedOut.isOutgoing)
        assertEquals(PEER, mappedOut.peerDeviceId)
        assertEquals(DeliveryState.FORWARDED, mappedOut.delivery)
        assertEquals(10 + DTNConfig.STORE_AND_FORWARD_TTL_MS, mappedOut.relayWindowEndsAt)
        assertEquals("hi", mappedOut.body)

        val mappedIn = DeliveryMapper.toConversationMessage(inc, LOCAL_DEVICE, statuses)
        assertFalse(mappedIn.isOutgoing)
        assertEquals(PEER, mappedIn.peerDeviceId)
        assertNull(mappedIn.delivery)
        assertNull(mappedIn.relayWindowEndsAt)
        assertEquals("yo", mappedIn.body)
    }

    @Test
    fun decodeBody_onlyForTextPayloads() {
        assertEquals("a", DeliveryMapper.decodeBody(stored("1", LOCAL_DEVICE, PEER, "a", 1, payloadType = 0)))
        assertEquals("b", DeliveryMapper.decodeBody(stored("2", PEER, LOCAL_DEVICE, "b", 1, payloadType = 1)))
        assertNull(DeliveryMapper.decodeBody(stored("3", PEER, LOCAL_DEVICE, "c", 1, payloadType = 7)))
    }

    @Test
    fun toSummary_copiesTheMessage() {
        val msg = stored("b1", LOCAL_DEVICE, PEER, "hi", 42, payloadType = 0)
        val summary = DeliveryMapper.toSummary(msg, LOCAL_DEVICE, emptyMap())
        assertEquals(PEER, summary.peerDeviceId)
        assertEquals("hi", summary.lastBody)
        assertEquals(42, summary.lastAt)
        assertTrue(summary.lastIsOutgoing)
        assertEquals(DeliveryState.UNKNOWN, summary.lastDelivery)
        assertNull(summary.lastRelayWindowEndsAt)
    }

    @Test
    fun toSummary_relayWindowOnlyWhileTheLastOutgoingMessageIsQueuedOrForwarded() {
        val ttl = DTNConfig.STORE_AND_FORWARD_TTL_MS
        val out = stored("b1", LOCAL_DEVICE, PEER, "hi", 42, payloadType = 0)
        val inc = stored("b2", PEER, LOCAL_DEVICE, "yo", 50, payloadType = DTNConfig.TYPE_P2P_MESSAGE)
        fun windowWith(state: DTNMessageState) = DeliveryMapper.toSummary(out, LOCAL_DEVICE, mapOf("b1" to state)).lastRelayWindowEndsAt

        assertEquals(42 + ttl, windowWith(DTNMessageState.PENDING))
        assertEquals(42 + ttl, windowWith(DTNMessageState.IN_MESH))
        assertNull(windowWith(DTNMessageState.DELIVERED))
        assertNull(windowWith(DTNMessageState.EXPIRED))
        assertNull(windowWith(DTNMessageState.FAILED))
        assertNull(DeliveryMapper.toSummary(inc, LOCAL_DEVICE, mapOf("b2" to DTNMessageState.PENDING)).lastRelayWindowEndsAt)
    }

    @Test
    fun toRelayQueue_mapsOwnBundlesAndCount() {
        val raw = RelayQueueSnapshotRaw(
            own = listOf(OutboundBundleRaw("b1", PEER, 100, DTNMessageState.PENDING, 3)),
            carryingForOthers = 4,
        )
        val snapshot = DeliveryMapper.toRelayQueue(raw, ownMessageIds = setOf("b1"))
        assertEquals(4, snapshot.carryingForOthers)
        val info = snapshot.own.single()
        assertEquals("b1", info.bundleId)
        assertEquals(PEER, info.destinationId)
        assertEquals(100 + DTNConfig.STORE_AND_FORWARD_TTL_MS, info.relayWindowEndsAt)
        assertEquals(DeliveryState.QUEUED, info.state)
        assertEquals(3, info.attemptedPeerCount)
    }

    @Test
    fun toRelayQueue_keepsOnlyTheOwnersMessagesAndCountsTheRestAsCarried() {
        val raw = RelayQueueSnapshotRaw(
            own = listOf(
                OutboundBundleRaw("mine", PEER, 100, DTNMessageState.PENDING, 0),
                OutboundBundleRaw("other-account", PEER, 200, DTNMessageState.IN_MESH, 1),
            ),
            carryingForOthers = 4,
        )
        val scoped = DeliveryMapper.toRelayQueue(raw, ownMessageIds = setOf("mine", "not-queued"))
        assertEquals(listOf("mine"), scoped.own.map { it.bundleId })
        assertEquals(5, scoped.carryingForOthers)

        val signedOut = DeliveryMapper.toRelayQueue(raw, ownMessageIds = emptySet())
        assertTrue(signedOut.own.isEmpty())
        assertEquals(6, signedOut.carryingForOthers)
    }
}
