package com.asylo.nexa.feature.chat

import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * "<name> is trusted" in the chat (blueprint 5.8) only for a Verify opened from this chat
 * ([ChatAction.VerifyOpened]): once, whether or not the chat's screen is showing when the change
 * happens, and never for trust changed elsewhere (PeerDetail announces its own; a chat left in
 * another tab's back stack must not announce it much later).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatTrustAnnouncementTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val networking = FakeNetworkingRepository()
    private val owner = MutableStateFlow<String?>("me")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel() = ChatViewModel(
        peerId = AMARA,
        messaging = FakeMessagingRepository(),
        networking = networking,
        identity = FakePeerKeys(),
        settings = FakeSecuritySettings(),
        mesh = FakeMeshController(),
        deviceStatus = FakeDeviceStatus(),
        outbox = ChatOutbox(backgroundScope, owner),
        ioDispatcher = dispatcher,
    )

    private fun TestScope.collectEvents(vm: ChatViewModel): List<ChatEvent> {
        val events = mutableListOf<ChatEvent>()
        backgroundScope.launch(dispatcher) { vm.events.collect { events += it } }
        return events
    }

    private fun trusted(name: String) = ChatEvent.Snackbar(UiText.Res(R.string.peer_detail_now_trusted, name))

    /**
     * What VerifyPeer's "Codes match: trust" leaves behind: the catalog now says TRUSTED. Written to
     * the catalog directly, never as `setPeerVisibility(TRUSTED)`, so the chat's rule is tested
     * without depending on which call Verify saves trust with (that call is being changed to pin
     * the compared key, and `setPeerVisibility(TRUSTED)` is then refused).
     */
    private fun trust() {
        val contacts = networking.peerContacts.value
        networking.peerContacts.value = contacts + (AMARA to contacts.getValue(AMARA).copy(visibility = PeerVisibility.TRUSTED))
    }

    @Test
    fun trust_after_verify_was_opened_from_the_chat_is_announced() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.VerifyOpened)
        trust()

        assertEquals(listOf(trusted("Amara")), events)
    }

    @Test
    fun the_announcement_waits_until_the_chat_collects_events_again() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        vm.onAction(ChatAction.VerifyOpened)
        // Chat is covered by Verify: nobody collects its state or events while trust changes.
        trust()

        // Back on screen: resumed, then its events are collected again.
        vm.onAction(ChatAction.ScreenResumed)
        val events = collectEvents(vm)
        assertEquals(listOf(trusted("Amara")), events)
    }

    @Test
    fun trust_changed_without_verify_opened_here_is_never_announced() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        // A chat in another tab's back stack, or one that opened PeerDetail (which announces itself).
        val vm = viewModel()
        trust()

        // When the user comes back much later, nothing is waiting either.
        vm.onAction(ChatAction.ScreenResumed)
        val events = collectEvents(vm)
        assertTrue(events.isEmpty())
    }

    @Test
    fun it_is_announced_once_per_verify() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.VerifyOpened)
        trust()
        // Trust removed and given again elsewhere before the chat is back: not announced again.
        networking.setPeerVisibility(AMARA, PeerVisibility.OPEN)
        trust()

        assertEquals(listOf(trusted("Amara")), events)
    }

    @Test
    fun a_verify_left_without_trusting_no_longer_counts_once_the_chat_is_back() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.VerifyOpened)
        vm.onAction(ChatAction.ScreenResumed) // back from Verify, still not trusted
        trust() // later, from PeerDetail or another tab

        assertTrue(events.isEmpty())
    }

    @Test
    fun the_first_value_and_an_already_trusted_peer_are_never_announced() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.onAction(ChatAction.VerifyOpened)
        // Contacts load after the chat opens, already trusted: not a change.
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY))
        // Verifying an already trusted peer again, and unrelated profile updates, are not changes.
        trust()
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY, lastSeen = 2_000L))

        assertTrue(events.isEmpty())
    }

    @Test
    fun trust_removal_and_blocking_are_not_announced() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.VerifyOpened)
        networking.setPeerVisibility(AMARA, PeerVisibility.OPEN)
        networking.setPeerVisibility(AMARA, PeerVisibility.BLOCKED)

        assertTrue(events.isEmpty())
    }

    @Test
    fun a_ghost_peer_is_named_by_its_short_fingerprint() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "ghost-0123456789", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.VerifyOpened)
        trust()

        assertEquals(listOf(trusted(KeyFingerprint.of(AMARA_KEY).short)), events)
    }

    @Test
    fun unblocking_then_verifying_announces_once() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.BLOCKED, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.onAction(ChatAction.Unblock)
        vm.onAction(ChatAction.VerifyOpened)
        trust()
        trust()

        assertEquals(listOf(ChatEvent.Snackbar(UiText.Res(R.string.chat_unblocked)), trusted("Amara")), events)
    }

    @Test
    fun became_trusted_needs_a_known_non_trusted_previous_value() {
        assertTrue(ChatLogic.becameTrusted(PeerVisibility.OPEN, PeerVisibility.TRUSTED))
        assertTrue(ChatLogic.becameTrusted(PeerVisibility.BLOCKED, PeerVisibility.TRUSTED))
        assertFalse(ChatLogic.becameTrusted(null, PeerVisibility.TRUSTED))
        assertFalse(ChatLogic.becameTrusted(PeerVisibility.TRUSTED, PeerVisibility.TRUSTED))
        assertFalse(ChatLogic.becameTrusted(PeerVisibility.OPEN, PeerVisibility.BLOCKED))
    }
}
