package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.MessagingSecurityMode.OPEN
import com.asylo.nexa.core.domain.model.MessagingSecurityMode.REQUIRE_TRUSTED
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules behind the chat and the conversation list. */
class ChatLogicTest {

    private val present = PeerKeyState.Present("AB".repeat(32))

    @Test
    fun blocked_always_blocks_and_trusted_only_needs_trust_then_a_key() {
        assertEquals(SendBlock.Blocked, ChatLogic.sendBlockOf(PeerVisibility.BLOCKED, OPEN, present))
        assertEquals(SendBlock.Blocked, ChatLogic.sendBlockOf(PeerVisibility.BLOCKED, REQUIRE_TRUSTED, present))
        assertEquals(SendBlock.NotTrusted, ChatLogic.sendBlockOf(PeerVisibility.OPEN, REQUIRE_TRUSTED, present))
        assertEquals(SendBlock.NotTrusted, ChatLogic.sendBlockOf(null, REQUIRE_TRUSTED, PeerKeyState.Missing))
        assertEquals(SendBlock.NoKey, ChatLogic.sendBlockOf(PeerVisibility.TRUSTED, REQUIRE_TRUSTED, PeerKeyState.Missing))
        assertNull(ChatLogic.sendBlockOf(PeerVisibility.TRUSTED, REQUIRE_TRUSTED, PeerKeyState.Loading))
        assertNull(ChatLogic.sendBlockOf(PeerVisibility.TRUSTED, REQUIRE_TRUSTED, present))
        // Open mode sends without a key (not encrypted).
        assertNull(ChatLogic.sendBlockOf(PeerVisibility.OPEN, OPEN, PeerKeyState.Missing))
        assertNull(ChatLogic.sendBlockOf(null, OPEN, PeerKeyState.Missing))
    }

    @Test
    fun encrypted_is_claimed_only_with_a_confirmed_key_and_never_while_blocked() {
        assertEquals(ChatSecurity.Open, ChatLogic.securityOf(OPEN, null, PeerKeyState.Missing))
        assertEquals(ChatSecurity.Encrypted, ChatLogic.securityOf(REQUIRE_TRUSTED, null, present))
        assertNull(ChatLogic.securityOf(REQUIRE_TRUSTED, null, PeerKeyState.Loading))
        assertNull(ChatLogic.securityOf(OPEN, SendBlock.Blocked, present))
        assertNull(ChatLogic.securityOf(REQUIRE_TRUSTED, SendBlock.NotTrusted, present))
    }

    @Test
    fun header_without_profile_or_key_uses_a_device_label_not_a_fingerprint() {
        val header = ChatLogic.header(AMARA, null, PeerKeyState.Missing, PeerPresenceUi.Unknown)
        assertEquals("Device 3F2A 91C0", header.title)
        assertFalse(header.titleIsFingerprint)
        assertNull(header.shortFingerprint)
        assertFalse(header.hasKey)
        assertEquals(TrustLevel.Unverified, header.trust)
    }

    @Test
    fun failed_optimistic_bubbles_stay_local_and_sent_ones_vanish_once_stored() {
        val pending = listOf(
            PendingSend("local-a", "one", 10, PendingStatus.Sent("bundle-1")),
            PendingSend("local-b", "two", 20, PendingStatus.Failed(SendFailure.NO_PEER_KEY)),
            PendingSend("local-c", "three", 30, PendingStatus.Sending),
        )
        val stored = listOf(message("bundle-1", body = "one", at = 11, outgoing = true, delivery = DeliveryState.DELIVERED))
        val bubbles = ChatLogic.buildItems(stored, pending) { 0 }.filterIsInstance<ChatItem.Bubble>()
        assertEquals(listOf("local-c", "local-b", "local-a"), bubbles.map { it.key })
        assertEquals(DeliveryIndicator.Delivered, bubbles.last().delivery)
        assertFalse(bubbles.last().local)
        assertTrue(bubbles[1].canRetry)
        assertEquals(DeliveryIndicator.Sending, bubbles.first().delivery)
        assertFalse(bubbles.first().canRetry)
    }

    @Test
    fun incoming_messages_have_no_delivery_state() {
        val bubble = ChatLogic.buildItems(listOf(message("in", at = 5)), emptyList()) { 0 }
            .filterIsInstance<ChatItem.Bubble>().single()
        assertNull(bubble.delivery)
        assertFalse(bubble.outgoing)
    }

    @Test
    fun day_buckets_follow_the_local_offset() {
        val day = MessageDays.DAY_MS
        // 23:30 UTC is already the next day at UTC+2.
        assertEquals(0L, MessageDays.localDay(day - 30 * 60_000L, 0))
        assertEquals(1L, MessageDays.localDay(day - 30 * 60_000L, 2 * 60 * 60_000))
        assertEquals(-1L, MessageDays.localDay(10L, -60_000))
    }

    @Test
    fun presence_prefers_connected_then_in_range_then_last_seen() {
        val connected = ConnectivityState(connectedDeviceIds = setOf(AMARA))
        val nearby = listOf(PeerEntity(endpointId = "e1", endpointName = "x", serviceId = "s", deviceId = AMARA))
        assertEquals(PeerPresenceUi.Connected, MessagingUiMapper.presenceOf(AMARA, connected, nearby, 5))
        assertEquals(PeerPresenceUi.InRange, MessagingUiMapper.presenceOf(AMARA, ConnectivityState(), nearby, 5))
        assertEquals(PeerPresenceUi.Away(5), MessagingUiMapper.presenceOf(AMARA, ConnectivityState(), emptyList(), 5))
        assertEquals(PeerPresenceUi.Unknown, MessagingUiMapper.presenceOf(AMARA, ConnectivityState(), emptyList(), 0))
    }

    @Test
    fun relay_window_math_is_bounded_and_rounds_minutes_up() {
        val start = 1_000_000L
        val end = start + 60 * 60_000L
        assertEquals(0f, MessagingUiMapper.relayConsumed(start, end, start), 0.0001f)
        assertEquals(0.5f, MessagingUiMapper.relayConsumed(start, end, start + 30 * 60_000L), 0.0001f)
        assertEquals(1f, MessagingUiMapper.relayConsumed(start, end, end + 5), 0.0001f)
        assertEquals(1f, MessagingUiMapper.relayConsumed(start, start, start), 0.0001f)
        assertEquals(42, MessagingUiMapper.minutesLeft(end, end - 41 * 60_000L - 30_000L))
        assertEquals(1, MessagingUiMapper.minutesLeft(end, end - 1))
        assertEquals(0, MessagingUiMapper.minutesLeft(end, end))
        assertTrue(MessagingUiMapper.isRetrying(end, end - 1))
        assertFalse(MessagingUiMapper.isRetrying(end, end))
        assertFalse(MessagingUiMapper.isRetrying(null, 0))
    }

    @Test
    fun bubbles_take_the_relay_window_from_the_data_layer() {
        // The window end comes from DTN (bundle creation + TTL); the UI never recomputes it.
        val queued = message("q", at = 1_000L, outgoing = true, relayEndsAt = 1_000L + 37 * 60_000L)
        val delivered = message("d", at = 2_000L, outgoing = true, delivery = DeliveryState.DELIVERED)
        val bubbles = ChatLogic.buildItems(listOf(queued, delivered), emptyList()) { 0 }.filterIsInstance<ChatItem.Bubble>()
        assertEquals(1_000L + 37 * 60_000L, bubbles.single { it.messageId == "q" }.relayEndsAt)
        assertNull(bubbles.single { it.messageId == "d" }.relayEndsAt)
    }

    @Test
    fun delivery_and_trust_mapping_is_total() {
        assertEquals(DeliveryIndicator.Queued, MessagingUiMapper.deliveryOf(DeliveryState.QUEUED))
        assertEquals(DeliveryIndicator.Forwarded, MessagingUiMapper.deliveryOf(DeliveryState.FORWARDED))
        assertEquals(DeliveryIndicator.Delivered, MessagingUiMapper.deliveryOf(DeliveryState.DELIVERED))
        assertEquals(DeliveryIndicator.Expired, MessagingUiMapper.deliveryOf(DeliveryState.EXPIRED))
        assertEquals(DeliveryIndicator.Failed, MessagingUiMapper.deliveryOf(DeliveryState.FAILED))
        assertEquals(DeliveryIndicator.Unknown, MessagingUiMapper.deliveryOf(DeliveryState.UNKNOWN))
        assertNull(MessagingUiMapper.deliveryOf(null))
        assertEquals(TrustLevel.Unverified, MessagingUiMapper.trustOf(null))
        assertEquals(TrustLevel.Unverified, MessagingUiMapper.trustOf(PeerVisibility.OPEN))
        assertEquals(TrustLevel.Trusted, MessagingUiMapper.trustOf(PeerVisibility.TRUSTED))
        assertEquals(TrustLevel.Blocked, MessagingUiMapper.trustOf(PeerVisibility.BLOCKED))
    }

    @Test
    fun identicon_seed_is_the_fingerprint_bytes() {
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, -1), MessagingUiMapper.identiconSeed("7F3AFF"))
        assertNull(MessagingUiMapper.identiconSeed(null))
        assertNull(MessagingUiMapper.identiconSeed(""))
    }
}
