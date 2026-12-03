package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.MessagingSecurityMode.OPEN
import com.asylo.nexa.core.domain.model.MessagingSecurityMode.REQUIRE_TRUSTED
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules behind the chat (shared messaging rules: core/ui/messaging/MessagingUiMapperTest). */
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
    fun bubbles_take_the_relay_window_from_the_data_layer() {
        // The window end comes from DTN (bundle creation + TTL); the UI never recomputes it.
        val queued = message("q", at = 1_000L, outgoing = true, relayEndsAt = 1_000L + 37 * 60_000L)
        val delivered = message("d", at = 2_000L, outgoing = true, delivery = DeliveryState.DELIVERED)
        val bubbles = ChatLogic.buildItems(listOf(queued, delivered), emptyList()) { 0 }.filterIsInstance<ChatItem.Bubble>()
        assertEquals(1_000L + 37 * 60_000L, bubbles.single { it.messageId == "q" }.relayEndsAt)
        assertNull(bubbles.single { it.messageId == "d" }.relayEndsAt)
    }
}
