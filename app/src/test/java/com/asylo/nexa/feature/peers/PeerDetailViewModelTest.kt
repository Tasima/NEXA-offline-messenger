package com.asylo.nexa.feature.peers

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class PeerDetailViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val networking = FakeNetworking()
    private val peers = FakePeerRepository()
    private val keys = FakeKeys()
    private val settings = FakeSettingsRepository()
    private val session = FakeSession()
    private val mesh = FakeMesh()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): Pair<PeerDetailViewModel, List<PeerDetailEvent>> {
        val vm = PeerDetailViewModel(PEER, networking, peers, keys, settings, session, mesh, dispatcher)
        val events = mutableListOf<PeerDetailEvent>()
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.events.toList(events) }
        return vm to events
    }

    private fun PeerDetailViewModel.content() = state.value as PeerDetailUiState.Content

    private fun messageIds(events: List<PeerDetailEvent>) =
        events.map { ((it as PeerDetailEvent.ShowMessage).text as UiText.Res).id }

    @Test
    fun unknown_peer_is_not_found() = runTest(dispatcher) {
        val (vm, _) = viewModel()
        assertEquals(PeerDetailUiState.NotFound, vm.state.value)
    }

    @Test
    fun maps_name_fingerprint_trust_presence_and_open_security() = runTest(dispatcher) {
        networking.put(profile(lastSeen = 5_000L, handshake = 4_000L))
        networking.connectivity.value = ConnectivityState(connectedDeviceIds = setOf(PEER))
        val (vm, _) = viewModel()

        val content = vm.content()
        assertEquals(PeerTitleUi.Name("Thandi"), content.title)
        assertEquals(KeyFingerprint.of(key(1)).hex, content.fingerprint?.hex)
        assertEquals(TrustLevel.Unverified, content.trust)
        assertEquals(PeerPresenceUi.Connected, content.presence)
        assertEquals(PeerSecurityUi.NotEncrypted, content.security)
        assertEquals(5_000L, content.lastSeenAt)
        assertEquals(4_000L, content.keysExchangedAt)
        assertFalse(content.keyChanged)
    }

    @Test
    fun the_encryption_key_wins_over_the_stored_profile_key() = runTest(dispatcher) {
        networking.put(profile(publicKey = key(1)))
        keys.peerKeys[PEER] = key(2)
        val (vm, _) = viewModel()
        assertEquals(KeyFingerprint.of(key(2)).hex, vm.content().fingerprint?.hex)
    }

    @Test
    fun falls_back_to_the_database_when_the_catalog_lacks_the_peer() = runTest(dispatcher) {
        peers.stored[PEER] = profile(name = null)
        networking.discoveredPeers.value = mapOf("e1" to PeerEntity("e1", "x", "s", deviceId = PEER))
        val (vm, _) = viewModel()
        val content = vm.content()
        assertEquals(PeerTitleUi.Fingerprint(KeyFingerprint.of(key(1)).short), content.title)
        assertEquals(PeerPresenceUi.InRange, content.presence)
    }

    @Test
    fun ghost_peer_without_key_uses_the_device_label() = runTest(dispatcher) {
        networking.put(profile(name = "ghost-0a1b2c3d4e", publicKey = null))
        val (vm, _) = viewModel()
        val content = vm.content()
        assertTrue(content.isGhostPeer)
        assertNull(content.fingerprint)
        assertEquals(PeerTitleUi.Device("3F2A 91C0"), content.title)
        assertFalse(content.hasKey)
    }

    @Test
    fun security_follows_mode_trust_and_key() {
        val trustedOnly = MessagingSecurityMode.REQUIRE_TRUSTED
        assertEquals(PeerSecurityUi.Encrypted, PeerDetailViewModel.securityOf(trustedOnly, PeerVisibility.TRUSTED, true))
        assertEquals(
            PeerSecurityUi.CantSendUntilVerified,
            PeerDetailViewModel.securityOf(trustedOnly, PeerVisibility.TRUSTED, false),
        )
        assertEquals(PeerSecurityUi.CantSendUntilVerified, PeerDetailViewModel.securityOf(trustedOnly, PeerVisibility.OPEN, true))
        assertEquals(
            PeerSecurityUi.NotEncrypted,
            PeerDetailViewModel.securityOf(MessagingSecurityMode.OPEN, PeerVisibility.TRUSTED, true),
        )
        assertEquals(PeerSecurityUi.Blocked, PeerDetailViewModel.securityOf(trustedOnly, PeerVisibility.BLOCKED, true))
    }

    @Test
    fun key_changed_flag_comes_from_the_networking_layer() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, _) = viewModel()
        networking.keyChangedPeers.value = setOf(PEER)
        assertTrue(vm.content().keyChanged)
    }

    @Test
    fun block_asks_first_then_uses_setPeerVisibility_only() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()

        vm.onAction(PeerDetailAction.BlockClicked)
        assertEquals(PeerDetailDialog.ConfirmBlock, vm.content().dialog)
        assertTrue(networking.visibilityCalls.isEmpty())

        vm.onAction(PeerDetailAction.ConfirmBlock)
        assertEquals(listOf(PEER to PeerVisibility.BLOCKED), networking.visibilityCalls)
        assertEquals(TrustLevel.Blocked, vm.content().trust)
        assertEquals(PeerSecurityUi.Blocked, vm.content().security)
        assertNull(vm.content().dialog)
        assertEquals(listOf(R.string.peer_detail_blocked_done), messageIds(events))
        assertEquals(0, peers.markTrustedCalls)
    }

    @Test
    fun remove_trust_and_unblock_set_open() = runTest(dispatcher) {
        networking.put(profile(visibility = PeerVisibility.TRUSTED))
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.RemoveTrustClicked)
        assertEquals(PeerDetailDialog.ConfirmRemoveTrust, vm.content().dialog)
        vm.onAction(PeerDetailAction.ConfirmRemoveTrust)
        assertEquals(TrustLevel.Unverified, vm.content().trust)

        networking.put(profile(visibility = PeerVisibility.BLOCKED))
        vm.onAction(PeerDetailAction.Unblock)
        assertEquals(TrustLevel.Unverified, vm.content().trust)
        assertEquals(
            listOf(PEER to PeerVisibility.OPEN, PEER to PeerVisibility.OPEN),
            networking.visibilityCalls,
        )
        assertEquals(listOf(R.string.peer_detail_trust_removed, R.string.peer_detail_unblocked_done), messageIds(events))
    }

    @Test
    fun a_failed_update_says_so_and_clears_busy() = runTest(dispatcher) {
        networking.put(profile())
        networking.failVisibility = true
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.ConfirmBlock)
        assertFalse(vm.content().busy)
        assertEquals(TrustLevel.Unverified, vm.content().trust)
        assertEquals(listOf(R.string.peer_detail_update_failed), messageIds(events))
    }

    @Test
    fun trust_from_a_verify_opened_here_is_announced_once() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.VerifyOpened)
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        vm.onAction(PeerDetailAction.ScreenResumed)

        assertEquals(TrustLevel.Trusted, vm.content().trust)
        val message = (events.single() as PeerDetailEvent.ShowMessage).text as UiText.Res
        assertEquals(R.string.peer_detail_now_trusted, message.id)
        assertEquals(UiText.Raw("Thandi"), message.args.single())

        // Trust removed and given again elsewhere: that Verify was already announced.
        networking.setPeerVisibility(PEER, PeerVisibility.OPEN)
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        assertEquals(1, events.size)
    }

    @Test
    fun one_verify_is_announced_once_even_before_the_screen_resumes() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.VerifyOpened)
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        // Still on top of PeerDetail (no ScreenResumed yet): removed and given again.
        networking.setPeerVisibility(PEER, PeerVisibility.OPEN)
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))

        assertEquals(listOf(R.string.peer_detail_now_trusted), messageIds(events))
    }

    @Test
    fun trust_given_elsewhere_is_not_announced() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        assertEquals(TrustLevel.Trusted, vm.content().trust)
        assertTrue(events.isEmpty())
    }

    @Test
    fun trust_given_elsewhere_while_off_screen_is_not_announced_on_return() = runTest(dispatcher) {
        networking.put(profile())
        val vm = PeerDetailViewModel(PEER, networking, peers, keys, settings, session, mesh, dispatcher)
        val events = mutableListOf<PeerDetailEvent>()
        backgroundScope.launch { vm.events.toList(events) }
        val shown = backgroundScope.launch { vm.state.collect {} }
        vm.onAction(PeerDetailAction.ScreenResumed)
        assertEquals(TrustLevel.Unverified, vm.content().trust)

        shown.cancel() // another tab is selected; this screen stays in its back stack
        advanceTimeBy(10_000) // past the state's stop timeout
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        backgroundScope.launch { vm.state.collect {} }
        vm.onAction(PeerDetailAction.ScreenResumed)

        assertEquals(TrustLevel.Trusted, vm.content().trust)
        assertTrue(events.isEmpty())
    }

    @Test
    fun a_verify_left_without_trusting_does_not_count_once_back() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.VerifyOpened)
        vm.onAction(PeerDetailAction.ScreenResumed) // back from Verify without trusting
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        assertTrue(events.isEmpty())
    }

    @Test
    fun trust_while_verify_is_on_top_is_announced_without_the_state_being_collected() = runTest(dispatcher) {
        networking.put(profile())
        val vm = PeerDetailViewModel(PEER, networking, peers, keys, settings, session, mesh, dispatcher)
        val events = mutableListOf<PeerDetailEvent>()
        backgroundScope.launch { vm.events.toList(events) }
        vm.onAction(PeerDetailAction.VerifyOpened)
        networking.trustPeerKey(PEER, KeyFingerprint.of(key(1)))
        assertEquals(listOf(R.string.peer_detail_now_trusted), messageIds(events))
    }

    @Test
    fun a_peer_already_trusted_on_open_is_not_announced() = runTest(dispatcher) {
        networking.put(profile(visibility = PeerVisibility.TRUSTED))
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.VerifyOpened)
        networking.put(profile(visibility = PeerVisibility.TRUSTED, name = "Thandi M"))
        assertTrue(events.isEmpty())
    }


    @Test
    fun disconnect_goes_through_the_mesh_controller() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        vm.onAction(PeerDetailAction.Disconnect)
        assertEquals(listOf(PEER), mesh.disconnected)
        assertEquals(listOf(R.string.peer_detail_disconnected), messageIds(events))
    }
}
