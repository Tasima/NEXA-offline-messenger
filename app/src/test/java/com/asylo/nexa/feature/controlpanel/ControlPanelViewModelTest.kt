package com.asylo.nexa.feature.controlpanel

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.OutboundBundleInfo
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.FakeDeviceStatus
import com.asylo.nexa.feature.networking.FakeMessaging
import com.asylo.nexa.feature.networking.FakeNetworkingRepository
import com.asylo.nexa.feature.networking.RecordingMesh
import com.asylo.nexa.feature.networking.SELF_ID
import com.asylo.nexa.feature.networking.endpoint
import com.asylo.nexa.feature.networking.key
import com.asylo.nexa.feature.networking.profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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
class ControlPanelViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val net = FakeNetworkingRepository()
    private val mesh = RecordingMesh().apply { status.value = MeshStatus(phase = MeshPhase.Running) }
    private val device = FakeDeviceStatus()
    private val messaging = FakeMessaging()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.start(granted: Boolean = true, locationRequired: Boolean = false): Pair<ControlPanelViewModel, MutableList<ControlPanelEvent>> {
        val vm = ControlPanelViewModel(net, mesh, device, messaging, { SELF_ID }, granted, locationRequired)
        val events = mutableListOf<ControlPanelEvent>()
        backgroundScope.launch { vm.state.collect { } }
        backgroundScope.launch { vm.events.collect { events += it } }
        runCurrent()
        return vm to events
    }

    @Test
    fun toggles_set_the_session_pause_flags() = runTest(dispatcher) {
        val (vm) = start()
        vm.onAction(ControlPanelAction.SetVisible(false))
        vm.onAction(ControlPanelAction.SetScanning(false))
        vm.onAction(ControlPanelAction.SetScanning(true))
        runCurrent()
        assertEquals(listOf(true), mesh.advertisingPaused)
        assertEquals(listOf(true, false), mesh.discoveryPaused)
        assertTrue(vm.state.value.mesh.advertisingPaused)
        assertFalse(vm.state.value.mesh.discoveryPaused)
    }

    @Test
    fun disconnect_uses_the_mesh_for_devices_and_the_transport_for_unresolved_links() = runTest(dispatcher) {
        net.discoveredPeers.value = mapOf(
            "e1" to endpoint("e1", "Thandi", deviceId = "d1"),
            "e2" to endpoint("e2", "Pixel"),
        )
        net.peerContacts.value = mapOf("d1" to profile("d1", "Thandi", publicKey = key(1)))
        net.connectivity.value = ConnectivityState(connectedEndpointIds = setOf("e1", "e2"), connectedDeviceIds = setOf("d1"))
        val (vm) = start()
        assertEquals(listOf("d1", "endpoint:e2"), vm.state.value.connected.map { it.key })
        assertTrue(vm.state.value.connected.last().identifying)

        vm.onAction(ControlPanelAction.Disconnect("d1"))
        vm.onAction(ControlPanelAction.Disconnect("endpoint:e2"))
        advanceUntilIdle()
        assertEquals(listOf("d1"), mesh.disconnects)
        assertEquals(listOf("e2"), net.disconnected)
        assertTrue(vm.state.value.disconnecting.isEmpty())
    }

    @Test
    fun restart_radios_asks_first_then_restarts_everything_once() = runTest(dispatcher) {
        val (vm, events) = start()
        vm.onAction(ControlPanelAction.RequestRestart)
        runCurrent()
        assertTrue(vm.state.value.confirmRestart)
        vm.onAction(ControlPanelAction.DismissRestart)
        runCurrent()
        assertFalse(vm.state.value.confirmRestart)
        assertEquals(0, mesh.restartAllCalls)

        vm.onAction(ControlPanelAction.RequestRestart)
        vm.onAction(ControlPanelAction.ConfirmRestart)
        advanceUntilIdle()
        assertEquals(1, mesh.restartAllCalls)
        assertFalse(vm.state.value.confirmRestart)
        assertFalse(vm.state.value.restarting)

        mesh.failRestart = true
        vm.onAction(ControlPanelAction.ConfirmRestart)
        advanceUntilIdle()
        assertEquals(listOf<ControlPanelEvent>(ControlPanelEvent.ShowMessage(UiText.Res(R.string.control_error_restart))), events)
    }

    @Test
    fun queue_summary_power_radios_and_last_contact_come_from_their_sources() = runTest(dispatcher) {
        // relayQueue is already scoped to the signed-in account by the data layer; shown as is.
        messaging.queue.value = RelayQueueSnapshot(
            own = listOf(
                bundle("b1", DeliveryState.QUEUED),
                bundle("b2", DeliveryState.FORWARDED),
                bundle("b3", DeliveryState.FORWARDED),
            ),
            carryingForOthers = 3,
        )
        device.status.value = DeviceStatus(batteryPercent = 14, bluetoothEnabled = true, wifiEnabled = false, locationEnabled = null)
        net.peerContacts.value = mapOf("d1" to profile("d1", "A", handshakeAt = 1_000L), "d2" to profile("d2", "B", handshakeAt = 5_000L))
        val (vm) = start(granted = false, locationRequired = true)
        val state = vm.state.value

        assertEquals(QueueSummaryUi(queued = 1, forwarded = 2, carryingForOthers = 3), state.queue)
        assertEquals(PowerUi.Low(14), state.power.profile)
        assertEquals(RadioState.On, state.bluetooth)
        assertEquals(RadioState.Off, state.wifi)
        assertEquals(RadioState.Unknown, state.location)
        assertTrue(state.permissionsMissing)
        assertEquals(5_000L, state.lastContactAt)

        net.connectivity.value = ConnectivityState(lastPeerContactAt = 9_000L)
        vm.onAction(ControlPanelAction.PermissionChanged(true))
        runCurrent()
        assertEquals(9_000L, vm.state.value.lastContactAt)
        assertFalse(vm.state.value.permissionsMissing)
    }

    @Test
    fun an_unavailable_relay_queue_shows_an_empty_summary() = runTest(dispatcher) {
        val failing = object : MessagingRepository by messaging {
            override val relayQueue = flow<RelayQueueSnapshot> { error("queue unavailable") }
        }
        val vm = ControlPanelViewModel(net, mesh, device, failing, { SELF_ID }, true, false)
        backgroundScope.launch { vm.state.collect { } }
        runCurrent()
        assertEquals(QueueSummaryUi(queued = 0, forwarded = 0, carryingForOthers = 0), vm.state.value.queue)
    }

    @Test
    fun mapper_rules_for_phase_power_and_location() {
        val idle = ConnectivityState()
        assertEquals(MeshPhaseUi.Off, ControlPanelMapper.meshSummary(MeshStatus(MeshPhase.Idle), idle).phase)
        assertEquals(MeshPhaseUi.Failed, ControlPanelMapper.meshSummary(MeshStatus(MeshPhase.Failed("x")), idle).phase)
        assertEquals(MeshPhaseUi.Starting, ControlPanelMapper.meshSummary(MeshStatus(MeshPhase.Starting), idle).phase)
        val relayPaused = MeshStatus(MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED))
        assertEquals(MeshPhaseUi.RelayPaused, ControlPanelMapper.meshSummary(relayPaused, idle).phase)
        val working = ConnectivityState(isDiscovering = true, discoveredEndpointCount = 5, connectedEndpointIds = setOf("a", "b"))
        val summary = ControlPanelMapper.meshSummary(MeshStatus(MeshPhase.Failed("x")), working)
        assertEquals(MeshPhaseUi.Running, summary.phase)
        assertEquals(2, summary.connectedCount)
        assertEquals(5, summary.nearbyCount)
        assertNull(summary.visibleAs)

        assertEquals(PowerUi.Charging, ControlPanelMapper.power(DeviceStatus(batteryPercent = 5, isCharging = true)).profile)
        assertEquals(PowerUi.Critical(9), ControlPanelMapper.power(DeviceStatus(batteryPercent = 9)).profile)
        assertEquals(PowerUi.Saver, ControlPanelMapper.power(DeviceStatus(batteryPercent = 80, isPowerSaveMode = true)).profile)
        assertEquals(PowerUi.Normal, ControlPanelMapper.power(DeviceStatus()).profile)

        assertNull(ControlPanelMapper.map(ControlPanelInputs(locationRequired = false)).location)
        val self = ControlPanelInputs(link = ConnectivityState(connectedDeviceIds = setOf(SELF_ID)), selfDeviceId = SELF_ID)
        assertTrue(ControlPanelMapper.connected(self).isEmpty())
    }

    private fun bundle(id: String, state: DeliveryState) =
        OutboundBundleInfo(id, "d1", createdAt = 0L, relayWindowEndsAt = 3_600_000L, state = state, attemptedPeerCount = 0)
}
