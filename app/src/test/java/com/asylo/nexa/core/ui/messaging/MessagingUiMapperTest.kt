package com.asylo.nexa.core.ui.messaging

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules shared by the Chats list and the Chat screen (moved with MessagingUi.kt). */
class MessagingUiMapperTest {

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
        val connected = ConnectivityState(connectedDeviceIds = setOf(PEER))
        val nearby = listOf(PeerEntity(endpointId = "e1", endpointName = "x", serviceId = "s", deviceId = PEER))
        assertEquals(PeerPresenceUi.Connected, MessagingUiMapper.presenceOf(PEER, connected, nearby, 5))
        assertEquals(PeerPresenceUi.InRange, MessagingUiMapper.presenceOf(PEER, ConnectivityState(), nearby, 5))
        assertEquals(PeerPresenceUi.Away(5), MessagingUiMapper.presenceOf(PEER, ConnectivityState(), emptyList(), 5))
        assertEquals(PeerPresenceUi.Unknown, MessagingUiMapper.presenceOf(PEER, ConnectivityState(), emptyList(), 0))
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

    private companion object {
        const val PEER = "3f2a91c0-0000-4000-8000-000000000000"
    }
}
