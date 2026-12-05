package com.asylo.nexa.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the deep-link parsing rule, including forged and malformed extras. */
class NotificationRouteTest {

    private val peer = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"

    @Test
    fun conversations_parses_and_ignores_any_peer_id() {
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse("conversations", null))
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse("conversations", peer))
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse("conversations", "../x"))
    }

    @Test
    fun chat_with_a_valid_uuid_opens_that_chat_lower_cased() {
        assertEquals(NotificationTarget.Chat(peer), NotificationRoute.parse("chat", peer))
        assertEquals(NotificationTarget.Chat(peer), NotificationRoute.parse("chat", peer.uppercase()))
    }

    @Test
    fun chat_with_a_forged_or_missing_peer_id_degrades_to_conversations() {
        val forged = listOf(
            null,
            "",
            "../x",
            "x",
            "$peer/../../etc",
            "$peer ",
            " $peer",
            "$peer\n",
            "${peer}0",
            peer.replace("-", ""),
            "zzzzzzzz-1b2c-4d5e-8f90-a1b2c3d4e5f6",
            "content://com.example/$peer",
            "a".repeat(10_000),
        )
        forged.forEach { value ->
            assertEquals("peer id <$value>", NotificationTarget.Conversations, NotificationRoute.parse("chat", value))
        }
    }

    @Test
    fun unknown_or_missing_routes_are_not_deep_links() {
        assertNull(NotificationRoute.parse(null, peer))
        assertNull(NotificationRoute.parse("", peer))
        assertNull(NotificationRoute.parse("Chat", peer))
        assertNull(NotificationRoute.parse("CONVERSATIONS", null))
        assertNull(NotificationRoute.parse("settings", null))
        assertNull(NotificationRoute.parse("chat/../settings", peer))
        assertNull(NotificationRoute.parse("x".repeat(1_000), peer))
    }

    @Test
    fun peer_id_validation() {
        assertTrue(NotificationRoute.isValidPeerId(peer))
        assertFalse(NotificationRoute.isValidPeerId(null))
        assertFalse(NotificationRoute.isValidPeerId("../x"))
    }

    @Test
    fun encode_round_trips_and_decode_revalidates() {
        val targets = listOf(NotificationTarget.Conversations, NotificationTarget.Chat(peer))
        targets.forEach { assertEquals(it, NotificationRoute.decode(NotificationRoute.encode(it))) }
        assertNull(NotificationRoute.decode(null))
        assertNull(NotificationRoute.decode("settings"))
        assertEquals(NotificationTarget.Conversations, NotificationRoute.decode("chat:../x"))
        assertEquals(NotificationTarget.Conversations, NotificationRoute.decode("chat"))
    }
}
