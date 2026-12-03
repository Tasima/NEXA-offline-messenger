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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * "<name> is trusted" after Verify was opened from the chat (blueprint 5.8): the chat announces
 * the change itself, whether or not its screen is showing when the change happens.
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

    @Test
    fun becoming_trusted_is_announced() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        networking.setPeerVisibility(AMARA, PeerVisibility.TRUSTED)

        assertEquals(listOf(trusted("Amara")), events)
    }

    @Test
    fun the_announcement_waits_until_the_chat_collects_events_again() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        // Chat is covered by Verify: nobody collects its state or events while trust changes.
        val vm = viewModel()
        networking.setPeerVisibility(AMARA, PeerVisibility.TRUSTED)

        val events = collectEvents(vm)
        assertEquals(listOf(trusted("Amara")), events)
    }

    @Test
    fun a_ghost_peer_is_named_by_its_short_fingerprint() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "ghost-0123456789", PeerVisibility.OPEN, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        networking.setPeerVisibility(AMARA, PeerVisibility.TRUSTED)

        assertEquals(listOf(trusted(KeyFingerprint.of(AMARA_KEY).short)), events)
    }

    @Test
    fun nothing_is_announced_for_an_already_trusted_peer_or_other_changes() = runTest(dispatcher) {
        // Contacts load after the chat opens, already trusted: not a change.
        val vm = viewModel()
        val events = collectEvents(vm)
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY))
        // Unrelated profile updates and trust removal or blocking are not announced either.
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY, lastSeen = 2_000L))
        networking.setPeerVisibility(AMARA, PeerVisibility.OPEN)
        networking.setPeerVisibility(AMARA, PeerVisibility.BLOCKED)

        assertTrue(events.isEmpty())
    }

    @Test
    fun unblocking_then_verifying_announces_once() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.BLOCKED, AMARA_KEY))
        val vm = viewModel()
        val events = collectEvents(vm)

        networking.setPeerVisibility(AMARA, PeerVisibility.OPEN)
        networking.setPeerVisibility(AMARA, PeerVisibility.TRUSTED)
        networking.setPeerVisibility(AMARA, PeerVisibility.TRUSTED)

        assertEquals(listOf(trusted("Amara")), events)
    }
}
