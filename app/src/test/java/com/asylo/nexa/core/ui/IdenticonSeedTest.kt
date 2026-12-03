package com.asylo.nexa.core.ui

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.AMARA
import com.asylo.nexa.feature.chat.AMARA_KEY
import com.asylo.nexa.feature.chat.ChatLogic
import com.asylo.nexa.feature.chat.ChatOutbox
import com.asylo.nexa.feature.chat.ChatViewModel
import com.asylo.nexa.feature.chat.FakeDeviceStatus
import com.asylo.nexa.feature.chat.FakeMessagingRepository
import com.asylo.nexa.feature.chat.FakeNetworkingRepository
import com.asylo.nexa.feature.chat.FakePeerKeys
import com.asylo.nexa.feature.chat.FakeSecuritySettings
import com.asylo.nexa.feature.chat.PeerHeaderUi
import com.asylo.nexa.feature.chat.PeerKeyState
import com.asylo.nexa.feature.chat.PeerSnapshot
import com.asylo.nexa.feature.chat.peerProfile
import com.asylo.nexa.feature.controlpanel.ControlPanelInputs
import com.asylo.nexa.feature.controlpanel.ControlPanelMapper
import com.asylo.nexa.feature.conversations.ConversationsLogic
import com.asylo.nexa.feature.conversations.PeerInputs
import com.asylo.nexa.feature.networking.NearbyInputs
import com.asylo.nexa.feature.networking.NearbyMapper
import com.asylo.nexa.feature.peers.FakeKeys
import com.asylo.nexa.feature.peers.FakeMesh
import com.asylo.nexa.feature.peers.FakeNetworking
import com.asylo.nexa.feature.peers.FakePeerRepository
import com.asylo.nexa.feature.peers.FakeSession
import com.asylo.nexa.feature.peers.FakeSettingsRepository
import com.asylo.nexa.feature.peers.PeerDetailUiState
import com.asylo.nexa.feature.peers.PeerDetailViewModel
import com.asylo.nexa.shell.FakeMeshController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

/**
 * One peer, one identicon: every PeerAvatar path seeds it from the signed-in account's stored
 * profile key, decoded by [identiconSeedOf]. Here the key store (the key messages are encrypted to)
 * and the transport (a discovered device's handshake key) both report OTHER keys than the profile;
 * each real mapper must still give the profile key's seed, while the fingerprint TEXT on Chat and
 * PeerDetail keeps showing the key store's key.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IdenticonSeedTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val profileKey = AMARA_KEY
    private val keyStoreKey = ByteArray(32) { (it * 13 + 5).toByte() }
    private val transportKey = ByteArray(32) { (it * 17 + 9).toByte() }
    private val profileSeed = MessageDigest.getInstance("SHA-256").digest(profileKey)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun seed_is_the_fingerprint_bytes_and_null_without_a_usable_hex() {
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, 0x91.toByte()), identiconSeedOf("7F3A91"))
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, 0x91.toByte()), identiconSeedOf("7f3a91"))
        assertArrayEquals(profileSeed, identiconSeedOf(KeyFingerprint.of(profileKey).hex))
        assertNull(identiconSeedOf(null))
        assertNull(identiconSeedOf(""))
        assertNull(identiconSeedOf("ABC"))
        assertNull(identiconSeedOf("ZZ"))
        assertNull(identiconSeedOf("7F 3A"))
    }

    @Test
    fun every_avatar_path_uses_the_profile_key_when_the_key_store_and_transport_disagree() = runTest(dispatcher) {
        val profile = peerProfile(AMARA, "Amara", PeerVisibility.OPEN, profileKey)
        val paths = avatarPaths(profile)

        paths.forEach { (path, hex) -> assertArrayEquals(path, profileSeed, identiconSeedOf(hex)) }
        // The fingerprint text is unchanged: Chat and PeerDetail show the key messages are encrypted to.
        val keyStoreHex = KeyFingerprint.of(keyStoreKey).hex
        assertEquals(keyStoreHex, chatViewModelHeader(profile).fingerprintHex)
        assertEquals(keyStoreHex, peerDetail(profile).fingerprint?.hex)
    }

    @Test
    fun without_a_profile_key_every_avatar_is_neutral_even_when_other_keys_exist() = runTest(dispatcher) {
        val keyless = peerProfile(AMARA, "Amara", PeerVisibility.OPEN, key = null)
        val paths = avatarPaths(keyless)

        paths.forEach { (path, hex) -> assertNull(path, identiconSeedOf(hex)) }
        // The key store's and the transport's keys are still shown as text where they were before.
        assertEquals(KeyFingerprint.of(keyStoreKey).hex, chatViewModelHeader(keyless).fingerprintHex)
        assertEquals(KeyFingerprint.of(keyStoreKey).hex, peerDetail(keyless).fingerprint?.hex)
        assertEquals(KeyFingerprint.of(transportKey).hex, nearbyLabel(mapOf(AMARA to keyless)).fingerprintHex)
    }

    @Test
    fun a_device_with_no_profile_for_this_account_gets_no_identicon() {
        // Discovered and identified by the transport, but not one of this account's contacts.
        val nearby = nearbyLabel(contacts = emptyMap())
        val controlPanel = controlPanelLabel(contacts = emptyMap())
        val chatTopBar = ChatLogic.header(AMARA, null, PeerKeyState.Present(KeyFingerprint.of(keyStoreKey).hex), PeerPresenceUi.Unknown)

        assertEquals(KeyFingerprint.of(transportKey).hex, nearby.fingerprintHex)
        listOf(nearby.avatarKeyHex, controlPanel.avatarKeyHex, chatTopBar.avatarKeyHex)
            .forEach { assertNull(identiconSeedOf(it)) }
    }

    /** The hex each PeerAvatar is drawn from, per screen, all through the real mappers. */
    private fun TestScope.avatarPaths(profile: PeerProfile): Map<String, String?> {
        val contacts = mapOf(AMARA to profile)
        val peers = PeerInputs(contacts = contacts)
        val keyStoreHex = KeyFingerprint.of(keyStoreKey).hex
        val snapshot = PeerSnapshot.of(profile)
        return mapOf(
            "Chats row" to ConversationsLogic.rows(listOf(ConversationSummary(AMARA, "hi", 1L, false, null)), peers, "self")
                .single().fingerprintHex,
            "New chat sheet" to ConversationsLogic.knownContacts(peers, emptySet(), "self").single().fingerprintHex,
            "Chat top bar" to ChatLogic.header(AMARA, snapshot, PeerKeyState.Present(keyStoreHex), PeerPresenceUi.Unknown)
                .avatarKeyHex,
            "Chat top bar (before the key read)" to ChatLogic.header(AMARA, snapshot, PeerKeyState.Loading, PeerPresenceUi.Unknown)
                .avatarKeyHex,
            "Chat top bar (ChatViewModel)" to chatViewModelHeader(profile).avatarKeyHex,
            "PeerDetail" to peerDetail(profile).avatarKeyHex,
            "PeerDetail (database fallback)" to peerDetail(profile, inCatalog = false).avatarKeyHex,
            "Nearby" to nearbyLabel(contacts).avatarKeyHex,
            "Connectivity & power" to controlPanelLabel(contacts).avatarKeyHex,
        )
    }

    private fun TestScope.chatViewModelHeader(profile: PeerProfile): PeerHeaderUi {
        val networking = FakeNetworkingRepository().apply { setPeers(profile) }
        val keys = FakePeerKeys().apply { keys[AMARA] = keyStoreKey }
        val vm = ChatViewModel(
            peerId = AMARA,
            messaging = FakeMessagingRepository(),
            networking = networking,
            identity = keys,
            settings = FakeSecuritySettings(),
            mesh = FakeMeshController(),
            deviceStatus = FakeDeviceStatus(),
            outbox = ChatOutbox(backgroundScope, MutableStateFlow("user-1")),
            ioDispatcher = dispatcher,
        )
        backgroundScope.launch { vm.state.collect {} }
        return vm.state.value.peer
    }

    private fun TestScope.peerDetail(profile: PeerProfile, inCatalog: Boolean = true): PeerDetailUiState.Content {
        val networking = FakeNetworking()
        val database = FakePeerRepository()
        if (inCatalog) networking.put(profile) else database.stored[AMARA] = profile
        val keys = FakeKeys().apply { peerKeys[AMARA] = keyStoreKey }
        val vm = PeerDetailViewModel(AMARA, networking, database, keys, FakeSettingsRepository(), FakeSession(), FakeMesh(), dispatcher)
        backgroundScope.launch { vm.state.collect {} }
        return vm.state.value as PeerDetailUiState.Content
    }

    private fun discovered() = mapOf("ep" to PeerEntity("ep", "Amara", "svc", deviceId = AMARA, publicKey = transportKey))

    private fun nearbyLabel(contacts: Map<String, PeerProfile>) =
        NearbyMapper.map(NearbyInputs(discovered = discovered(), contacts = contacts, selfDeviceId = "self"))
            .inRange.single().label

    private fun controlPanelLabel(contacts: Map<String, PeerProfile>) =
        ControlPanelMapper.connected(
            ControlPanelInputs(link = ConnectivityState(connectedDeviceIds = setOf(AMARA)), discovered = discovered(), contacts = contacts),
        ).single().label
}
