package com.asylo.nexa.feature.chat

import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.core.ui.messaging.MeshProblem
import com.asylo.nexa.core.ui.messaging.MessageDays
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.shell.FakeMeshController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val messaging = FakeMessagingRepository()
    private val networking = FakeNetworkingRepository()
    private val keys = FakePeerKeys()
    private val settings = FakeSecuritySettings()
    private val mesh = FakeMeshController()
    private val device = FakeDeviceStatus()
    private val owner = MutableStateFlow<String?>("me")
    private val events = mutableListOf<ChatEvent>()
    private var now = 1_700_000_000_000L
    private var clientIds = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        networking.setPeers(peerProfile(AMARA, "Amara", key = AMARA_KEY))
        keys.keys[AMARA] = AMARA_KEY
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(outbox: ChatOutbox = ChatOutbox(backgroundScope, owner)): ChatViewModel {
        val vm = ChatViewModel(
            peerId = AMARA,
            messaging = messaging,
            networking = networking,
            identity = keys,
            settings = settings,
            mesh = mesh,
            deviceStatus = device,
            outbox = outbox,
            ioDispatcher = dispatcher,
            clock = { now },
            offsetAt = { 0 },
            newClientId = { "c${++clientIds}" },
        )
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        backgroundScope.launch(dispatcher) { vm.events.collect { events += it } }
        return vm
    }

    private fun ChatViewModel.bubbles() = state.value.items.filterIsInstance<ChatItem.Bubble>()

    @Test
    fun header_shows_name_fingerprint_and_the_open_security_claim() = runTest(dispatcher) {
        val vm = viewModel()
        val state = vm.state.value
        assertEquals("Amara", state.peer.title)
        assertFalse(state.peer.titleIsFingerprint)
        assertEquals(KeyFingerprint.of(AMARA_KEY).short, state.peer.shortFingerprint)
        assertTrue(state.peer.hasKey)
        assertEquals(TrustLevel.Unverified, state.peer.trust)
        assertEquals(ChatSecurity.Open, state.security)
        assertNull(state.sendBlock)
        assertFalse(state.isLoading)
    }

    @Test
    fun ghost_peer_is_titled_by_fingerprint_only() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "ghost-0a1b2c3d4e", key = AMARA_KEY))
        val state = viewModel().state.value
        assertTrue(state.peer.titleIsFingerprint)
        assertTrue(state.peer.isGhost)
        assertEquals(KeyFingerprint.of(AMARA_KEY).short, state.peer.title)
        assertNull(state.peer.shortFingerprint)
    }

    @Test
    fun gates_follow_block_trust_and_key_rules() = runTest(dispatcher) {
        val vm = viewModel()
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.BLOCKED, AMARA_KEY))
        assertEquals(SendBlock.Blocked, vm.state.value.sendBlock)
        assertNull(vm.state.value.security)

        settings.messagingSecurityModeFlow.value = MessagingSecurityMode.REQUIRE_TRUSTED
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        assertEquals(SendBlock.NotTrusted, vm.state.value.sendBlock)

        keys.keys.remove(AMARA)
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, null))
        assertEquals(SendBlock.NoKey, vm.state.value.sendBlock)

        keys.keys[AMARA] = AMARA_KEY
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY))
        assertNull(vm.state.value.sendBlock)
        assertEquals(ChatSecurity.Encrypted, vm.state.value.security)
        assertEquals(TrustLevel.Trusted, vm.state.value.peer.trust)
    }

    @Test
    fun optimistic_bubble_keeps_its_key_once_stored_under_the_bundle_id() = runTest(dispatcher) {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        messaging.sendGate = gate
        vm.onAction(ChatAction.Send("  Are you at the gate?  "))

        val sending = vm.bubbles().single()
        assertEquals("local-c1", sending.key)
        assertEquals(DeliveryIndicator.Sending, sending.delivery)
        assertTrue(sending.local)
        assertEquals(AMARA to "Are you at the gate?", messaging.sent.single())

        gate.complete(Unit)
        messaging.store(AMARA, message("bundle-1", body = "Are you at the gate?", at = now, outgoing = true))

        val stored = vm.bubbles().single()
        assertEquals("local-c1", stored.key)
        assertEquals("bundle-1", stored.messageId)
        assertEquals(DeliveryIndicator.Queued, stored.delivery)
        assertFalse(stored.local)
    }

    @Test
    fun failed_send_shows_not_sent_returns_the_text_and_can_be_retried() = runTest(dispatcher) {
        val vm = viewModel()
        messaging.sendResults += SendResult.Failed(SendFailure.RECIPIENT_NOT_TRUSTED)
        vm.onAction(ChatAction.Send("hello"))

        val failed = vm.bubbles().single()
        assertEquals(DeliveryIndicator.Failed, failed.delivery)
        assertEquals(SendFailure.RECIPIENT_NOT_TRUSTED, failed.failure)
        assertTrue(failed.canRetry)
        assertTrue(ChatEvent.RestoreDraft("hello") in events)

        now += 5_000
        vm.onAction(ChatAction.Retry(failed.key))
        assertTrue(ChatEvent.ClearDraftIfEquals("hello") in events)
        assertEquals(2, messaging.sent.size)
        val retried = vm.bubbles().single()
        assertEquals(failed.key, retried.key)
        assertNull(retried.failure)
        assertEquals(now, retried.timeMillis)
    }

    @Test
    fun blank_text_is_never_sent() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(ChatAction.Send("   \n "))
        assertTrue(messaging.sent.isEmpty())
        assertTrue(vm.bubbles().isEmpty())
    }

    @Test
    fun messages_get_day_headers_newest_first() = runTest(dispatcher) {
        val day = MessageDays.DAY_MS
        messaging.store(
            AMARA,
            message("m1", at = 3 * day + 1_000),
            message("m2", at = 4 * day + 2_000, outgoing = true),
            message("m3", at = 4 * day + 3_000),
        )
        val keysInOrder = viewModel().state.value.items.map { it.key }
        assertEquals(listOf("m3", "m2", "day-4", "m1", "day-3"), keysInOrder)
    }

    @Test
    fun sheets_open_and_close() = runTest(dispatcher) {
        messaging.store(AMARA, message("m1", at = now))
        val vm = viewModel()
        vm.onAction(ChatAction.OpenInfo("m1"))
        assertEquals("m1", vm.state.value.infoBubble?.messageId)
        vm.onAction(ChatAction.DismissSheet)
        assertNull(vm.state.value.sheet)
        vm.onAction(ChatAction.OpenRelayWindow)
        assertEquals(ChatSheet.RelayWindow, vm.state.value.sheet)
    }

    @Test
    fun connect_now_requests_a_connection_and_rereads_the_key() = runTest(dispatcher) {
        settings.messagingSecurityModeFlow.value = MessagingSecurityMode.REQUIRE_TRUSTED
        keys.keys.remove(AMARA)
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, null))
        val vm = viewModel()
        assertEquals(SendBlock.NoKey, vm.state.value.sendBlock)

        keys.keys[AMARA] = AMARA_KEY
        vm.onAction(ChatAction.ConnectNow)
        assertEquals(listOf(AMARA), networking.connectRequests)
        assertFalse(vm.state.value.isConnecting)
        assertNull(vm.state.value.sendBlock)
        assertTrue(ChatEvent.Snackbar(UiText.Res(R.string.chat_connected)) in events)
    }

    @Test
    fun failed_connection_says_so() = runTest(dispatcher) {
        networking.connectResult = false
        val vm = viewModel()
        vm.onAction(ChatAction.ConnectNow)
        assertTrue(ChatEvent.Snackbar(UiText.Res(R.string.chat_connect_failed)) in events)
    }

    @Test
    fun unblock_reopens_the_composer() = runTest(dispatcher) {
        networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.BLOCKED, AMARA_KEY))
        val vm = viewModel()
        assertEquals(SendBlock.Blocked, vm.state.value.sendBlock)
        vm.onAction(ChatAction.Unblock)
        assertEquals(listOf(AMARA to PeerVisibility.OPEN), networking.visibilityWrites)
        assertNull(vm.state.value.sendBlock)
        assertTrue(ChatEvent.Snackbar(UiText.Res(R.string.chat_unblocked)) in events)
    }

    @Test
    fun attach_mic_and_copy_emit_events() = runTest(dispatcher) {
        messaging.store(AMARA, message("m1", body = "north side", at = now))
        val vm = viewModel()
        vm.onAction(ChatAction.Attach)
        vm.onAction(ChatAction.Mic)
        vm.onAction(ChatAction.Copy("m1"))
        val notAvailable = ChatEvent.Snackbar(UiText.Res(R.string.chat_not_available))
        assertEquals(listOf(notAvailable, notAvailable, ChatEvent.CopyText("north side")), events)
    }

    @Test
    fun presence_reflects_connectivity() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(PeerPresenceUi.Away(1_000L), vm.state.value.peer.presence)
        networking.connectivity.value = ConnectivityState(connectedDeviceIds = setOf(AMARA))
        assertEquals(PeerPresenceUi.Connected, vm.state.value.peer.presence)
    }

    @Test
    fun load_error_can_be_retried() = runTest(dispatcher) {
        messaging.failConversation = true
        val vm = viewModel()
        assertTrue(vm.state.value.loadError)
        messaging.failConversation = false
        vm.onAction(ChatAction.RetryLoad)
        assertFalse(vm.state.value.loadError)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun security_banner_collapses_and_expands() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.state.value.bannerCollapsed)
        vm.onAction(ChatAction.ToggleSecurityBanner)
        assertTrue(vm.state.value.bannerCollapsed)
    }

    @Test
    fun resending_a_failed_text_from_the_composer_drops_the_old_failed_bubble() = runTest(dispatcher) {
        val vm = viewModel()
        messaging.sendResults += SendResult.Failed(SendFailure.UNKNOWN)
        vm.onAction(ChatAction.Send("hello"))
        assertTrue(vm.bubbles().single().canRetry)

        vm.onAction(ChatAction.Send("hello "))
        val bubble = vm.bubbles().single()
        assertEquals("local-c2", bubble.key)
        assertFalse(bubble.canRetry)
    }

    @Test
    fun a_failure_after_the_chat_closed_shows_when_it_opens_again() = runTest(dispatcher) {
        val outbox = ChatOutbox(backgroundScope, owner)
        val first = viewModel(outbox)
        val gate = CompletableDeferred<Unit>()
        messaging.sendGate = gate
        messaging.sendResults += SendResult.Failed(SendFailure.UNKNOWN)
        first.onAction(ChatAction.Send("on my way"))
        first.viewModelScope.cancel() // the user left the chat while NEXA was still connecting

        gate.complete(Unit)
        val reopened = viewModel(outbox).bubbles().single()
        assertEquals("on my way", reopened.text)
        assertTrue(reopened.canRetry)
        assertTrue(events.none { it is ChatEvent.RestoreDraft })
    }

    @Test
    fun failed_sends_of_another_account_are_not_shown() = runTest(dispatcher) {
        val outbox = ChatOutbox(backgroundScope, owner)
        messaging.sendResults += SendResult.Failed(SendFailure.UNKNOWN)
        viewModel(outbox).onAction(ChatAction.Send("private"))
        owner.value = "someone-else"
        assertTrue(viewModel(outbox).bubbles().isEmpty())
    }

    @Test
    fun mesh_strip_follows_radios_and_mesh_state() = runTest(dispatcher) {
        val vm = viewModel()
        assertNull(vm.state.value.meshBanner)

        networking.connectivity.value = ConnectivityState()
        assertEquals(MeshProblem.MeshOff, vm.state.value.meshBanner)
        mesh.status.value = MeshStatus(phase = MeshPhase.Starting)
        assertNull(vm.state.value.meshBanner)
        mesh.status.value = MeshStatus(phase = MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED))
        assertEquals(MeshProblem.RelayPaused, vm.state.value.meshBanner)

        device.status.value = DeviceStatus(bluetoothEnabled = false, wifiEnabled = false)
        assertEquals(MeshProblem.RadiosOff, vm.state.value.meshBanner)
    }
}
