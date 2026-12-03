package com.asylo.nexa.feature.peers

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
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
class VerifyPeerViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val networking = FakeNetworking()
    private val peers = FakePeerRepository()
    private val keys = FakeKeys()
    private val session = FakeSession()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): Pair<VerifyPeerViewModel, List<VerifyPeerEvent>> {
        val vm = VerifyPeerViewModel(PEER, networking, peers, keys, session, dispatcher)
        val events = mutableListOf<VerifyPeerEvent>()
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.events.toList(events) }
        return vm to events
    }

    private fun VerifyPeerViewModel.content() = state.value as VerifyPeerUiState.Content

    @Test
    fun shows_their_code_and_your_code() = runTest(dispatcher) {
        networking.put(profile())
        keys.peerKeys[PEER] = key(1)
        val (vm, _) = viewModel()
        val content = vm.content()
        assertEquals(PeerTitleUi.Name("Thandi"), content.peerTitle)
        assertEquals(KeyFingerprint.of(key(1)).hex, content.theirCode?.hex)
        assertEquals(KeyFingerprint.of(key(9)).hex, content.yourCode?.hex)
        assertTrue(content.hasKey)
        assertEquals(QrCheck.None, content.qrCheck)
    }

    @Test
    fun no_key_means_nothing_to_compare() = runTest(dispatcher) {
        networking.put(profile(publicKey = null))
        keys.deviceKey = null
        val (vm, events) = viewModel()
        assertFalse(vm.content().hasKey)
        assertNull(vm.content().yourCode)
        vm.onAction(VerifyPeerAction.CodesMatch)
        assertTrue(networking.trustCalls.isEmpty())
        assertTrue(networking.visibilityCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun unknown_peer_is_not_found() = runTest(dispatcher) {
        val (vm, _) = viewModel()
        assertEquals(VerifyPeerUiState.NotFound, vm.state.value)
    }

    @Test
    fun codes_match_trusts_the_compared_key() = runTest(dispatcher) {
        networking.put(profile())
        networking.keyChangedPeers.value = setOf(PEER)
        val (vm, events) = viewModel()
        vm.onAction(VerifyPeerAction.CodesMatch)
        assertEquals(listOf(PEER to KeyFingerprint.of(key(1)).hex), networking.trustCalls)
        assertTrue(networking.visibilityCalls.isEmpty())
        assertEquals(listOf(VerifyPeerEvent.Verified), events)
        assertEquals(TrustLevel.Trusted, vm.content().trust)
        assertTrue(networking.keyChangedPeers.value.isEmpty())
        assertEquals(0, peers.markTrustedCalls)
    }

    @Test
    fun codes_match_pins_the_code_on_screen_not_the_rows_older_key() = runTest(dispatcher) {
        // The row still holds K1, but the key NEXA encrypts to (shown on screen) is K2.
        networking.put(profile(publicKey = key(1)))
        keys.peerKeys[PEER] = key(2)
        val (vm, events) = viewModel()
        assertEquals(KeyFingerprint.of(key(2)).hex, vm.content().theirCode?.hex)

        vm.onAction(VerifyPeerAction.CodesMatch)

        assertEquals(listOf(PEER to KeyFingerprint.of(key(2)).hex), networking.trustCalls)
        assertTrue(networking.visibilityCalls.isEmpty())
        assertEquals(listOf(VerifyPeerEvent.Verified), events)
    }

    @Test
    fun a_key_that_changed_after_it_was_shown_is_never_trusted() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        val shown = vm.content().theirCode
        keys.peerKeys[PEER] = key(5) // a new key arrives without a catalog update

        vm.onAction(VerifyPeerAction.CodesMatch)

        assertTrue(networking.trustCalls.isEmpty())
        val message = (events.single() as VerifyPeerEvent.ShowMessage).text as UiText.Res
        assertEquals(R.string.verify_key_changed_while_open, message.id)
        assertEquals(KeyFingerprint.of(key(5)).hex, vm.content().theirCode?.hex)
        assertFalse(shown?.hex == vm.content().theirCode?.hex)
        assertTrue(vm.content().codeChanged)
        assertFalse(vm.content().busy)
    }

    @Test
    fun a_code_swapped_on_screen_needs_acknowledging_before_trust() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        assertFalse(vm.content().codeChanged)

        // The handshake stores a new key and the catalog follows: the code on screen swaps.
        networking.put(profile(publicKey = key(5)))
        assertEquals(KeyFingerprint.of(key(5)).hex, vm.content().theirCode?.hex)
        assertTrue(vm.content().codeChanged)
        assertFalse(vm.content().canTrust)
        val message = (events.single() as VerifyPeerEvent.ShowMessage).text as UiText.Res
        assertEquals(R.string.verify_key_changed_while_open, message.id)

        vm.onAction(VerifyPeerAction.CodesMatch)
        assertTrue(networking.trustCalls.isEmpty())

        // Acknowledged: the new code is the one being compared, and only it can be trusted.
        vm.onAction(VerifyPeerAction.AcknowledgeCodeChange)
        assertFalse(vm.content().codeChanged)
        vm.onAction(VerifyPeerAction.CodesMatch)
        assertEquals(listOf(PEER to KeyFingerprint.of(key(5)).hex), networking.trustCalls)
        assertEquals(VerifyPeerEvent.Verified, events.last())
    }

    @Test
    fun entering_key_changed_while_open_blocks_trust() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, _) = viewModel()
        networking.keyChangedPeers.value = setOf(PEER)
        assertTrue(vm.content().codeChanged)
        vm.onAction(VerifyPeerAction.CodesMatch)
        assertTrue(networking.trustCalls.isEmpty())
    }

    @Test
    fun a_peer_only_in_the_database_can_be_trusted() = runTest(dispatcher) {
        peers.stored[PEER] = profile() // not in the live catalog, no key in KeyManager
        val (vm, events) = viewModel()
        assertEquals(KeyFingerprint.of(key(1)).hex, vm.content().theirCode?.hex)
        vm.onAction(VerifyPeerAction.CodesMatch)
        // The re-check reads the same database key as the screen, so the save is attempted.
        assertEquals(listOf(PEER to KeyFingerprint.of(key(1)).hex), networking.trustCalls)
        assertFalse(vm.content().codeChanged)
        assertFalse(VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_key_changed_while_open)) in events)
    }

    @Test
    fun a_failed_save_reports_and_stays() = runTest(dispatcher) {
        networking.put(profile())
        networking.failTrust = true
        val (vm, events) = viewModel()
        vm.onAction(VerifyPeerAction.CodesMatch)
        val message = (events.single() as VerifyPeerEvent.ShowMessage).text as UiText.Res
        assertEquals(R.string.verify_save_failed, message.id)
        assertFalse(vm.content().busy)
    }

    @Test
    fun mismatch_offers_block_which_blocks_and_leaves() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, events) = viewModel()
        vm.onAction(VerifyPeerAction.CodesDontMatch)
        assertEquals(MismatchDialog.OfferBlock, vm.content().mismatchDialog)
        vm.onAction(VerifyPeerAction.DismissDialog)
        assertNull(vm.content().mismatchDialog)
        assertTrue(networking.visibilityCalls.isEmpty())

        vm.onAction(VerifyPeerAction.CodesDontMatch)
        vm.onAction(VerifyPeerAction.ConfirmBlock)
        assertEquals(listOf(PEER to PeerVisibility.BLOCKED), networking.visibilityCalls)
        assertEquals(listOf(VerifyPeerEvent.Blocked), events)
        assertNull(vm.content().mismatchDialog)
    }

    @Test
    fun mismatch_on_a_trusted_peer_removes_trust_even_when_not_blocked() = runTest(dispatcher) {
        networking.put(profile(visibility = PeerVisibility.TRUSTED))
        val (vm, _) = viewModel()
        assertEquals(TrustLevel.Trusted, vm.content().trust)

        vm.onAction(VerifyPeerAction.CodesDontMatch)
        assertEquals(MismatchDialog.TrustRemoved, vm.content().mismatchDialog)
        vm.onAction(VerifyPeerAction.DismissDialog) // "Keep unverified"

        assertEquals(listOf(PEER to PeerVisibility.OPEN), networking.visibilityCalls)
        assertEquals(TrustLevel.Unverified, vm.content().trust)
        assertNull(vm.content().mismatchDialog)
    }

    @Test
    fun mismatch_on_a_trusted_peer_reports_a_failed_untrust() = runTest(dispatcher) {
        networking.put(profile(visibility = PeerVisibility.TRUSTED))
        networking.failVisibility = true
        val (vm, events) = viewModel()
        vm.onAction(VerifyPeerAction.CodesDontMatch)
        assertNull(vm.content().mismatchDialog)
        assertFalse(vm.content().busy)
        val message = (events.single() as VerifyPeerEvent.ShowMessage).text as UiText.Res
        assertEquals(R.string.verify_untrust_failed, message.id)
    }

    @Test
    fun qr_scan_only_compares_device_ids() = runTest(dispatcher) {
        networking.put(profile())
        val (vm, _) = viewModel()
        vm.onAction(VerifyPeerAction.QrScanned(" ${PEER.uppercase()} "))
        assertEquals(QrCheck.SameDevice, vm.content().qrCheck)
        assertEquals(TrustLevel.Unverified, vm.content().trust)
        vm.onAction(VerifyPeerAction.QrScanned("aaaaaaaa-1b2c-4d5e-8f90-a1b2c3d4e5f6"))
        assertEquals(QrCheck.DifferentDevice, vm.content().qrCheck)
        assertTrue(networking.visibilityCalls.isEmpty())
        assertTrue(networking.trustCalls.isEmpty())
    }
}
