package com.asylo.nexa.feature.identity.finddevice

import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.identity.FakeNetworking
import com.asylo.nexa.feature.identity.FakePeers
import com.asylo.nexa.feature.identity.FakeSecuritySettings
import com.asylo.nexa.feature.identity.FakeSession
import com.asylo.nexa.feature.identity.peerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class FindDeviceViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val id = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"
    private val session = FakeSession()
    private val networking = FakeNetworking()
    private val peers = FakePeers()
    private val settings = FakeSecuritySettings()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: FindDeviceViewModel, val events: MutableList<FindDeviceEvent>)

    private fun TestScope.start(): Harness {
        val vm = FindDeviceViewModel(id, session, networking, peers, settings)
        val events = mutableListOf<FindDeviceEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        runCurrent()
        return Harness(vm, events)
    }

    @Test
    fun header_shows_a_device_id_prefix() = runTest(dispatcher) {
        assertEquals("3F2A 91C0", start().vm.state.value.deviceIdPrefix)
    }

    @Test
    fun an_already_connected_device_opens_its_chat_without_connecting() = runTest(dispatcher) {
        networking.connected += id
        val harness = start()
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.OpenChat(id)), harness.events)
        assertTrue(networking.connectCalls.isEmpty())
    }

    @Test
    fun a_successful_connection_opens_the_chat_after_a_ten_second_bounded_attempt() = runTest(dispatcher) {
        networking.connect = { _, _ -> true }
        val harness = start()
        assertEquals(listOf(id to FindDeviceViewModel.CONNECT_TIMEOUT_MS), networking.connectCalls)
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.OpenChat(id)), harness.events)
    }

    @Test
    fun cancel_stops_the_attempt_and_never_opens_the_chat() = runTest(dispatcher) {
        networking.connect = { _, _ ->
            delay(5_000)
            true
        }
        val harness = start()
        assertEquals(FindPhase.Connecting, harness.vm.state.value.phase)

        harness.vm.onAction(FindDeviceAction.Cancel)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.Close), harness.events)
    }

    @Test
    fun a_blocked_device_waits_for_unblock_then_searches() = runTest(dispatcher) {
        peers.profiles[id] = peerProfile(id, PeerVisibility.BLOCKED)
        val harness = start()
        assertEquals(FindPhase.Blocked, harness.vm.state.value.phase)
        assertTrue(networking.connectCalls.isEmpty())

        harness.vm.onAction(FindDeviceAction.Unblock)
        runCurrent()
        assertEquals(listOf(id to PeerVisibility.OPEN), networking.visibilityCalls)
        assertEquals(1, networking.connectCalls.size)
        assertEquals(FindPhase.NotFound, harness.vm.state.value.phase)
    }

    @Test
    fun a_failed_unblock_says_so_and_stays_blocked() = runTest(dispatcher) {
        networking.peerContacts.value = mapOf(id to peerProfile(id, PeerVisibility.BLOCKED))
        networking.visibilityResult = { _, _ -> null }
        val harness = start()
        harness.vm.onAction(FindDeviceAction.Unblock)
        runCurrent()
        assertEquals(FindPhase.Blocked, harness.vm.state.value.phase)
        assertFalse(harness.vm.state.value.busy)
        assertEquals(
            listOf<FindDeviceEvent>(FindDeviceEvent.ShowMessage(UiText.Res(R.string.identity_find_unblock_failed))),
            harness.events,
        )
    }

    @Test
    fun not_found_shows_the_sheet_which_can_be_dismissed_and_reopened() = runTest(dispatcher) {
        val harness = start()
        val state = harness.vm.state.value
        assertEquals(FindPhase.NotFound, state.phase)
        assertTrue(state.sheetVisible)
        assertFalse(state.knownPeer)

        harness.vm.onAction(FindDeviceAction.DismissSheet)
        runCurrent()
        assertFalse(harness.vm.state.value.sheetVisible)
        harness.vm.onAction(FindDeviceAction.ShowOptions)
        runCurrent()
        assertTrue(harness.vm.state.value.sheetVisible)

        harness.vm.onAction(FindDeviceAction.Retry)
        runCurrent()
        assertEquals(2, networking.connectCalls.size)
    }

    @Test
    fun save_and_message_stores_an_unknown_device_without_a_name_as_open() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(FindDeviceAction.MessageAnyway)
        runCurrent()
        val saved = peers.upserts.single()
        assertEquals(id, saved.deviceId)
        assertNull(saved.displayName)
        assertEquals(PeerVisibility.OPEN, saved.visibility)
        assertEquals("user-1", saved.ownerUserId)
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.OpenChat(id)), harness.events)
    }

    @Test
    fun a_known_peer_is_never_overwritten() = runTest(dispatcher) {
        networking.peerContacts.value = mapOf(id to peerProfile(id, PeerVisibility.TRUSTED))
        settings.messagingSecurityModeFlow.value = MessagingSecurityMode.REQUIRE_TRUSTED
        val harness = start()
        val state = harness.vm.state.value
        assertTrue(state.knownPeer)
        assertTrue(state.canMessageAnyway)

        harness.vm.onAction(FindDeviceAction.MessageAnyway)
        runCurrent()
        assertTrue(peers.upserts.isEmpty())
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.OpenChat(id)), harness.events)
    }

    @Test
    fun trusted_only_mode_refuses_to_save_an_unknown_device() = runTest(dispatcher) {
        settings.messagingSecurityModeFlow.value = MessagingSecurityMode.REQUIRE_TRUSTED
        val harness = start()
        assertTrue(harness.vm.state.value.trustedOnly)
        assertFalse(harness.vm.state.value.canMessageAnyway)

        harness.vm.onAction(FindDeviceAction.MessageAnyway)
        runCurrent()
        assertTrue(peers.upserts.isEmpty())
        assertTrue(harness.events.isEmpty())
    }

    @Test
    fun open_nearby_closes_and_ignores_later_actions() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(FindDeviceAction.OpenNearby)
        harness.vm.onAction(FindDeviceAction.MessageAnyway)
        runCurrent()
        assertEquals(listOf<FindDeviceEvent>(FindDeviceEvent.OpenNearby), harness.events)
        assertTrue(peers.upserts.isEmpty())
    }
}
