package com.asylo.nexa.feature.conversations

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.feature.chat.AMARA
import com.asylo.nexa.feature.chat.AMARA_KEY
import com.asylo.nexa.feature.chat.FakeDeviceStatus
import com.asylo.nexa.feature.chat.FakeMessagingRepository
import com.asylo.nexa.feature.chat.FakeNetworkingRepository
import com.asylo.nexa.feature.chat.LOCAL_ID
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.THANDI
import com.asylo.nexa.feature.chat.THANDI_KEY
import com.asylo.nexa.feature.chat.peerProfile
import com.asylo.nexa.shell.FakeMeshController
import com.asylo.nexa.shell.FakeSessionRepository
import com.asylo.nexa.shell.account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ConversationsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val messaging = FakeMessagingRepository()
    private val networking = FakeNetworkingRepository()
    private val session = FakeSessionRepository(SessionState.SignedIn(account()))
    private val mesh = FakeMeshController().apply { status.value = MeshStatus(MeshPhase.Running) }
    private val device = FakeDeviceStatus()

    private val blocked = "b0b0b0b0-0000-4000-8000-000000000000"
    private val stranger = "c0c0c0c0-0000-4000-8000-000000000000"

    /** A window end the UI could not compute from lastAt (42 minutes, not the 1h TTL). */
    private val thandiWindowEnd = 200L + 42 * 60_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        networking.setPeers(
            peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY, lastSeen = 50),
            peerProfile(THANDI, "ghost-0a1b2c3d4e", PeerVisibility.TRUSTED, THANDI_KEY),
            peerProfile(blocked, "Spammer", PeerVisibility.BLOCKED),
            peerProfile(stranger, "Sipho", PeerVisibility.OPEN, lastSeen = 90),
        )
        messaging.summaries.value = listOf(
            ConversationSummary(AMARA, "north side", 100, lastIsOutgoing = false, lastDelivery = null),
            ConversationSummary(THANDI, "on my way", 200, lastIsOutgoing = true, lastDelivery = DeliveryState.QUEUED, lastRelayWindowEndsAt = thandiWindowEnd),
            ConversationSummary(blocked, "buy now", 300, lastIsOutgoing = false, lastDelivery = null),
            ConversationSummary(LOCAL_ID, "note to self", 400, lastIsOutgoing = true, lastDelivery = DeliveryState.DELIVERED),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(granted: Boolean = true): ConversationsViewModel {
        val vm = ConversationsViewModel(messaging, networking, session, mesh, device, { LOCAL_ID }, granted)
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        return vm
    }

    private fun ConversationsViewModel.ids() = state.value.rows.map { it.peerId }

    @Test
    fun rows_are_newest_first_without_self_or_blocked_peers() = runTest(dispatcher) {
        val vm = viewModel()
        val state = vm.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf(THANDI, AMARA), vm.ids())

        val ghost = state.rows.first()
        assertTrue(ghost.titleIsFingerprint)
        assertTrue(ghost.isGhost)
        assertEquals(KeyFingerprint.of(THANDI_KEY).short, ghost.title)
        assertTrue(ghost.previewOutgoing)
        assertEquals(DeliveryIndicator.Queued, ghost.lastDelivery)
        // The relay window end is the data layer's (DTN bundle creation + TTL), not recomputed here.
        assertEquals(thandiWindowEnd, ghost.lastRelayEndsAt)
        assertEquals(TrustLevel.Trusted, ghost.trust)

        val amara = state.rows.last()
        assertEquals("Amara", amara.title)
        assertEquals(KeyFingerprint.of(AMARA_KEY).short, amara.shortFingerprint)
        assertNull(amara.lastDelivery)
        assertEquals(PeerPresenceUi.Away(50), amara.presence)
    }

    @Test
    fun filters_select_connected_trusted_and_blocked() = runTest(dispatcher) {
        val vm = viewModel()
        networking.connectivity.value = ConnectivityState(connectedDeviceIds = setOf(AMARA))
        vm.onAction(ConversationsAction.SelectFilter(ConversationFilter.Connected))
        assertEquals(listOf(AMARA), vm.ids())
        vm.onAction(ConversationsAction.SelectFilter(ConversationFilter.Trusted))
        assertEquals(listOf(THANDI), vm.ids())
        vm.onAction(ConversationsAction.SelectFilter(ConversationFilter.Blocked))
        assertEquals(listOf(blocked), vm.ids())
    }

    @Test
    fun search_matches_names_and_fingerprints_but_not_message_text() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(ConversationsAction.QueryChanged("ama"))
        assertEquals(listOf(AMARA), vm.ids())

        val fragment = KeyFingerprint.of(THANDI_KEY).short.substring(5, 14).lowercase()
        vm.onAction(ConversationsAction.QueryChanged(fragment))
        assertEquals(listOf(THANDI), vm.ids())

        vm.onAction(ConversationsAction.QueryChanged("north"))
        assertTrue(vm.ids().isEmpty())
        assertEquals(ConversationsEmpty.NoSearchMatch("north"), vm.state.value.empty)
    }

    @Test
    fun empty_states_distinguish_nothing_yet_from_an_empty_filter() = runTest(dispatcher) {
        messaging.summaries.value = emptyList()
        val vm = viewModel()
        assertEquals(ConversationsEmpty.NoConversations, vm.state.value.empty)
        vm.onAction(ConversationsAction.SelectFilter(ConversationFilter.Blocked))
        assertEquals(ConversationsEmpty.NothingInFilter(ConversationFilter.Blocked), vm.state.value.empty)

        messaging.summaries.value = listOf(ConversationSummary(AMARA, "hi", 10, false, null))
        vm.onAction(ConversationsAction.SelectFilter(ConversationFilter.Trusted))
        assertEquals(ConversationsEmpty.NothingInFilter(ConversationFilter.Trusted), vm.state.value.empty)
    }

    @Test
    fun load_error_is_reported_and_retry_recovers() = runTest(dispatcher) {
        messaging.failSummaries = true
        val vm = ConversationsViewModel(messaging, networking, session, mesh, device, { LOCAL_ID }, true)
        assertTrue(vm.state.value.isLoading)
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        assertTrue(vm.state.value.loadError)
        assertNull(vm.state.value.empty)

        messaging.failSummaries = false
        vm.onAction(ConversationsAction.Retry)
        assertFalse(vm.state.value.loadError)
        assertEquals(listOf(THANDI, AMARA), vm.ids())
    }

    @Test
    fun mesh_banner_shows_only_blocking_problems_in_order() = runTest(dispatcher) {
        val vm = viewModel(granted = false)
        assertEquals(MeshBanner.NoAccess, vm.state.value.banner)

        vm.onAction(ConversationsAction.NearbyPermissionChanged(true))
        device.status.value = DeviceStatus(bluetoothEnabled = false, wifiEnabled = false)
        assertEquals(MeshBanner.RadiosOff, vm.state.value.banner)

        device.status.value = DeviceStatus(bluetoothEnabled = true, wifiEnabled = false)
        networking.connectivity.value = ConnectivityState()
        mesh.status.value = MeshStatus(MeshPhase.Idle)
        assertEquals(MeshBanner.MeshOff, vm.state.value.banner)

        mesh.status.value = MeshStatus(MeshPhase.Starting)
        assertNull(vm.state.value.banner)
        networking.connectivity.value = ConnectivityState(isDiscovering = true)
        mesh.status.value = MeshStatus(MeshPhase.Running)
        assertNull(vm.state.value.banner)
    }

    @Test
    fun a_relay_android_paused_has_its_own_banner_whose_restart_restarts_the_mesh() = runTest(dispatcher) {
        val vm = viewModel()
        networking.connectivity.value = ConnectivityState()
        mesh.status.value = MeshStatus(MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED))
        assertEquals(MeshBanner.RelayPaused, vm.state.value.banner)
        // Any other failure is still "Mesh off".
        mesh.status.value = MeshStatus(MeshPhase.Failed(MeshPhase.REASON_START_TIMEOUT))
        assertEquals(MeshBanner.MeshOff, vm.state.value.banner)

        vm.onAction(ConversationsAction.RestartMesh)
        assertEquals(1, mesh.restartAllCalls)
    }

    @Test
    fun new_chat_sheet_offers_known_contacts_without_a_conversation() = runTest(dispatcher) {
        val vm = viewModel()
        assertNull(vm.state.value.newChat)
        networking.connectivity.value = ConnectivityState(discoveredEndpointCount = 3)
        vm.onAction(ConversationsAction.OpenNewChat)
        val sheet = vm.state.value.newChat!!
        assertEquals(3, sheet.inRangeCount)
        assertEquals(listOf(stranger), sheet.knownContacts.map { it.peerId })
        assertEquals("Sipho", sheet.knownContacts.single().title)
        vm.onAction(ConversationsAction.DismissNewChat)
        assertNull(vm.state.value.newChat)
    }
}
