package com.asylo.nexa.feature.networking

import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class NearbyViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val net = FakeNetworkingRepository()
    private val mesh = RecordingMesh().apply { status.value = MeshStatus(phase = MeshPhase.Running) }
    private val device = FakeDeviceStatus()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: NearbyViewModel, val events: MutableList<NearbyEvent>)

    /** Wraps [delegate] and knows whether code is running inside one of its own dispatches. */
    private class TrackingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var running = false
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            delegate.dispatch(context) {
                running = true
                try {
                    block.run()
                } finally {
                    running = false
                }
            }
        }
    }

    private fun TestScope.start(
        permission: PermissionStatus = PermissionStatus.Granted,
        main: CoroutineDispatcher = dispatcher,
    ): Harness {
        val vm = NearbyViewModel(net, mesh, device, { SELF_ID }, permission, locationRequired = false, mainDispatcher = main)
        val events = mutableListOf<NearbyEvent>()
        backgroundScope.launch { vm.state.collect { } }
        backgroundScope.launch { vm.events.collect { events += it } }
        runCurrent()
        return Harness(vm, events)
    }

    private fun Harness.row(endpointId: String) = vm.state.value.let { it.unidentified + it.inRange + it.connected }
        .first { it.endpointId == endpointId }

    @Test
    fun connect_requests_on_main_then_handshakes_then_opens_the_chat() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"))
        // A main dispatcher distinct from the ViewModel scope's, to see where the request ran.
        val main = TrackingDispatcher(StandardTestDispatcher(testScheduler, name = "main"))
        val requestedOnMain = mutableListOf<Boolean>()
        net.onRequest = { requestedOnMain += main.running }
        val h = start(main = main)

        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        assertEquals(listOf("e1"), net.requested)
        assertEquals(listOf(true), requestedOnMain)
        assertFalse(main.running)
        assertEquals(ConnectUi.Requesting, h.row("e1").connect)

        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"))
        runCurrent()
        assertEquals(ConnectUi.Handshaking, h.row("e1").connect)

        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben", deviceId = "d1"))
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"), connectedDeviceIds = setOf("d1"))
        runCurrent()
        assertEquals(listOf<NearbyEvent>(NearbyEvent.OpenChat("d1")), h.events)
        assertEquals("d1", h.vm.state.value.connected.single().deviceId)
        assertEquals(ConnectUi.Idle, h.vm.state.value.connected.single().connect)
    }

    @Test
    fun a_failure_event_for_the_endpoint_marks_the_row_failed_and_retry_requests_again() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"), "e2" to endpoint("e2", "Ana"))
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        net.events.tryEmit(NetworkingEvent.ConnectionError("e2"))
        runCurrent()
        assertEquals(ConnectUi.Requesting, h.row("e1").connect)

        net.events.tryEmit(NetworkingEvent.ConnectionRequestFailed("e1", "Ben", "8012"))
        runCurrent()
        assertEquals(ConnectUi.Failed, h.row("e1").connect)

        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        assertEquals(listOf("e1", "e1"), net.requested)
        assertEquals(ConnectUi.Requesting, h.row("e1").connect)
    }

    @Test
    fun a_failure_emitted_during_the_request_is_not_missed() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"))
        net.onRequest = { net.events.tryEmit(NetworkingEvent.ConnectionRejected(it)) }
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        assertEquals(ConnectUi.Failed, h.row("e1").connect)
    }

    @Test
    fun no_answer_within_ten_seconds_times_out() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"))
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        advanceTimeBy(NearbyViewModel.CONNECT_TIMEOUT_MS - 1)
        runCurrent()
        assertEquals(ConnectUi.Requesting, h.row("e1").connect)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(ConnectUi.TimedOut, h.row("e1").connect)
        assertTrue(h.events.isEmpty())
        // The pending request is withdrawn so a late link cannot come up after "No response".
        assertEquals(listOf("e1"), net.cancelled)
        assertTrue(net.disconnected.isEmpty())
    }

    @Test
    fun a_timeout_during_the_key_exchange_drops_the_half_open_link() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"))
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"))
        runCurrent()
        assertEquals(ConnectUi.Handshaking, h.row("e1").connect)

        advanceTimeBy(NearbyViewModel.CONNECT_TIMEOUT_MS + 1)
        runCurrent()
        assertEquals(listOf("e1"), net.cancelled)
        assertTrue(net.disconnected.isEmpty())
        // The half-open link is gone but the row stays listed, showing "No response".
        assertFalse("e1" in net.connectivity.value.connectedEndpointIds)
        assertEquals(ConnectUi.TimedOut, h.row("e1").connect)
        assertTrue(h.events.isEmpty())
    }

    @Test
    fun cancel_withdraws_a_pending_request_and_drops_a_half_open_link_but_keeps_both_rows() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben"), "e2" to endpoint("e2", "Ana"))
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        h.vm.onAction(NearbyAction.Connect("e2"))
        runCurrent()
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"))
        runCurrent()

        h.vm.onAction(NearbyAction.CancelConnect("e2"))
        h.vm.onAction(NearbyAction.CancelConnect("e1"))
        runCurrent()
        assertEquals(listOf("e2", "e1"), net.cancelled)
        assertTrue(net.disconnected.isEmpty())
        assertEquals(ConnectUi.Idle, h.row("e1").connect)
        assertEquals(ConnectUi.Idle, h.row("e2").connect)
        advanceTimeBy(NearbyViewModel.CONNECT_TIMEOUT_MS * 2)
        runCurrent()
        assertEquals(ConnectUi.Idle, h.row("e1").connect)
        assertEquals(ConnectUi.Idle, h.row("e2").connect)
        assertEquals(listOf("e2", "e1"), net.cancelled)
        assertTrue(h.events.isEmpty())
    }

    @Test
    fun cancel_keeps_a_link_whose_handshake_already_finished() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Ben", deviceId = "d1"))
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"), connectedDeviceIds = setOf("d1"))
        val h = start()

        h.vm.onAction(NearbyAction.CancelConnect("e1"))
        runCurrent()
        assertTrue(net.cancelled.isEmpty())
        assertTrue(net.disconnected.isEmpty())
        assertEquals("d1", h.vm.state.value.connected.single().deviceId)
    }

    @Test
    fun a_connect_that_resolves_to_a_blocked_device_disconnects_and_never_opens_the_chat() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Spam"))
        net.peerContacts.value = mapOf("d4" to profile("d4", "Spam", PeerVisibility.BLOCKED))
        val h = start()
        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        net.discoveredPeers.value = mapOf("e1" to endpoint("e1", "Spam", deviceId = "d4"))
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1"), connectedDeviceIds = setOf("d4"))
        runCurrent()
        assertEquals(listOf<NearbyEvent>(NearbyEvent.ShowMessage(UiText.Res(R.string.nearby_connect_blocked))), h.events)
        assertEquals(listOf("d4"), mesh.disconnects)

        // A known blocked device is never connected from Nearby.
        net.requested.clear()
        h.vm.onAction(NearbyAction.Connect("e1"))
        runCurrent()
        assertTrue(net.requested.isEmpty())
    }

    @Test
    fun refresh_restarts_discovery_only_and_reports_progress() = runTest(dispatcher) {
        val restart = CompletableDeferred<Unit>()
        mesh.restartDiscoveryGate = restart
        val h = start()
        h.vm.onAction(NearbyAction.Refresh)
        runCurrent()
        assertTrue(h.vm.state.value.isRefreshing)
        assertEquals(1, mesh.restartDiscoveryCalls)

        // A second pull while the restart runs is ignored.
        h.vm.onAction(NearbyAction.Refresh)
        runCurrent()
        assertEquals(1, mesh.restartDiscoveryCalls)

        restart.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, mesh.restartDiscoveryCalls)
        assertEquals(0, mesh.restartAllCalls)
        assertFalse(h.vm.state.value.isRefreshing)
    }

    @Test
    fun start_scanning_unpauses_or_restarts_discovery_and_retry_restarts_the_mesh() = runTest(dispatcher) {
        val h = start()
        mesh.status.value = MeshStatus(phase = MeshPhase.Running, discoveryPaused = true)
        h.vm.onAction(NearbyAction.StartScanning)
        assertEquals(listOf(false), mesh.discoveryPaused)

        h.vm.onAction(NearbyAction.StartScanning)
        advanceUntilIdle()
        assertEquals(1, mesh.restartDiscoveryCalls)

        mesh.status.value = MeshStatus(phase = MeshPhase.Idle)
        h.vm.onAction(NearbyAction.StartScanning)
        assertEquals(1, mesh.ensureStartedCalls)

        h.vm.onAction(NearbyAction.RetryMesh)
        advanceUntilIdle()
        assertEquals(1, mesh.restartAllCalls)
    }

    @Test
    fun permission_changes_drive_the_access_gate() = runTest(dispatcher) {
        val h = start(PermissionStatus.NotRequested)
        assertEquals(NearbyGate.PermissionsMissing(permanentlyDenied = false), h.vm.state.value.gate)
        h.vm.onAction(NearbyAction.PermissionChanged(PermissionStatus.Granted))
        runCurrent()
        assertEquals(NearbyGate.NotScanning, h.vm.state.value.gate)
    }

    @Test
    fun discovery_and_advertising_failures_become_snackbars_and_blocked_toggles() = runTest(dispatcher) {
        val h = start()
        net.events.tryEmit(NetworkingEvent.DiscoveryFailed("boom"))
        net.events.tryEmit(NetworkingEvent.AdvertisingFailed(null))
        runCurrent()
        assertEquals(
            listOf<NearbyEvent>(
                NearbyEvent.ShowMessage(UiText.Res(R.string.nearby_error_discovery)),
                NearbyEvent.ShowMessage(UiText.Res(R.string.nearby_error_advertising)),
            ),
            h.events,
        )
        h.vm.onAction(NearbyAction.ToggleBlocked)
        runCurrent()
        assertTrue(h.vm.state.value.blockedExpanded)
    }
}
