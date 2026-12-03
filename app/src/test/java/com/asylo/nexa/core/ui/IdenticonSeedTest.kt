package com.asylo.nexa.core.ui

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.feature.chat.AMARA
import com.asylo.nexa.feature.chat.AMARA_KEY
import com.asylo.nexa.feature.chat.ChatLogic
import com.asylo.nexa.feature.chat.PeerKeyState
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.PeerSnapshot
import com.asylo.nexa.feature.chat.peerProfile
import com.asylo.nexa.feature.controlpanel.ControlPanelInputs
import com.asylo.nexa.feature.controlpanel.ControlPanelMapper
import com.asylo.nexa.feature.conversations.ConversationsLogic
import com.asylo.nexa.feature.conversations.PeerInputs
import com.asylo.nexa.feature.networking.NearbyInputs
import com.asylo.nexa.feature.networking.NearbyMapper
import com.asylo.nexa.feature.peers.toUi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.MessageDigest

/**
 * One peer key gives one identicon everywhere: every PeerAvatar path carries the key's fingerprint
 * hex and decodes it with [identiconSeedOf], so the seed is always the SHA-256 of the public key.
 */
class IdenticonSeedTest {

    private val expected = MessageDigest.getInstance("SHA-256").digest(AMARA_KEY)
    private val profile = peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY)

    @Test
    fun seed_is_the_fingerprint_bytes_and_null_without_a_usable_hex() {
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, 0x91.toByte()), identiconSeedOf("7F3A91"))
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, 0x91.toByte()), identiconSeedOf("7f3a91"))
        assertArrayEquals(expected, identiconSeedOf(KeyFingerprint.of(AMARA_KEY).hex))
        assertNull(identiconSeedOf(null))
        assertNull(identiconSeedOf(""))
        assertNull(identiconSeedOf("ABC"))
        assertNull(identiconSeedOf("ZZ"))
        assertNull(identiconSeedOf("7F 3A"))
    }

    @Test
    fun the_same_peer_gets_the_same_seed_on_every_avatar_path() {
        val contacts = mapOf(AMARA to profile)
        val peers = PeerInputs(contacts = contacts)

        val chatsRow = ConversationsLogic.rows(listOf(ConversationSummary(AMARA, "hi", 1L, false, null)), peers, "self")
            .single().fingerprintHex
        val newChatContact = ConversationsLogic.knownContacts(peers, emptySet(), "self").single().fingerprintHex
        val keyStoreHex = KeyFingerprint.of(AMARA_KEY).hex
        val chatTopBar = ChatLogic.header(AMARA, PeerSnapshot.of(profile), PeerKeyState.Present(keyStoreHex), PeerPresenceUi.Unknown)
            .fingerprintHex
        val chatTopBarBeforeKeyRead = ChatLogic.header(AMARA, PeerSnapshot.of(profile), PeerKeyState.Loading, PeerPresenceUi.Unknown)
            .fingerprintHex
        val nearby = NearbyMapper.map(
            NearbyInputs(
                discovered = mapOf("ep" to PeerEntity("ep", "Amara", "svc", deviceId = AMARA, publicKey = AMARA_KEY)),
                contacts = contacts,
                selfDeviceId = "self",
            ),
        ).inRange.single().label.fingerprintHex
        val controlPanel = ControlPanelMapper.connected(
            ControlPanelInputs(link = ConnectivityState(connectedDeviceIds = setOf(AMARA)), contacts = contacts),
        ).single().label.fingerprintHex
        // PeerDetail and Verify map the key the messaging layer uses with KeyFingerprint.toUi().
        val peerDetail = KeyFingerprint.of(AMARA_KEY).toUi().hex

        val paths = mapOf(
            "Chats row" to chatsRow,
            "New chat sheet" to newChatContact,
            "Chat top bar" to chatTopBar,
            "Chat top bar (profile key)" to chatTopBarBeforeKeyRead,
            "Nearby" to nearby,
            "Connectivity & power" to controlPanel,
            "PeerDetail" to peerDetail,
        )
        paths.forEach { (path, hex) -> assertArrayEquals(path, expected, identiconSeedOf(hex)) }
    }

    @Test
    fun without_a_key_every_path_falls_back_to_initials() {
        val keyless = peerProfile(AMARA, "Amara", PeerVisibility.OPEN, key = null)
        val peers = PeerInputs(contacts = mapOf(AMARA to keyless))

        val chatsRow = ConversationsLogic.rows(listOf(ConversationSummary(AMARA, "hi", 1L, false, null)), peers, "self")
            .single().fingerprintHex
        val chatTopBar = ChatLogic.header(AMARA, PeerSnapshot.of(keyless), PeerKeyState.Missing, PeerPresenceUi.Unknown)
            .fingerprintHex
        val nearby = NearbyMapper.map(
            NearbyInputs(
                discovered = mapOf("ep" to PeerEntity("ep", "Amara", "svc", deviceId = AMARA)),
                contacts = mapOf(AMARA to keyless),
            ),
        ).inRange.single().label.fingerprintHex

        assertEquals(listOf(null, null, null), listOf(chatsRow, chatTopBar, nearby).map(::identiconSeedOf))
    }
}
