package com.asylo.nexa.shell

import com.asylo.nexa.core.designsystem.component.statusbar.BatteryImpact
import com.asylo.nexa.core.designsystem.component.statusbar.ConnectivityOverride
import com.asylo.nexa.core.designsystem.component.statusbar.LinkState
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarMapperTest {

    private val running = ConnectivityState(isAdvertising = true, isDiscovering = true)
    private val meshRunning = MeshStatus(MeshPhase.Running)

    private fun device(
        percent: Int? = 80,
        charging: Boolean = false,
        saver: Boolean = false,
        bt: Boolean? = true,
        wifi: Boolean? = true,
    ) = DeviceStatus(percent, charging, saver, bt, wifi, locationEnabled = true)

    @Test
    fun power_thresholds_on_battery() {
        assertEquals(PowerUi.Normal, StatusBarMapper.powerOf(device(percent = 21)))
        assertEquals(PowerUi.Low(20), StatusBarMapper.powerOf(device(percent = 20)))
        assertEquals(PowerUi.Low(11), StatusBarMapper.powerOf(device(percent = 11)))
        assertEquals(PowerUi.Critical(10), StatusBarMapper.powerOf(device(percent = 10)))
        assertEquals(PowerUi.Critical(0), StatusBarMapper.powerOf(device(percent = 0)))
    }

    @Test
    fun charging_wins_over_low_critical_and_saver() {
        assertEquals(PowerUi.Charging, StatusBarMapper.powerOf(device(percent = 5, charging = true)))
        assertEquals(PowerUi.Charging, StatusBarMapper.powerOf(device(percent = 15, charging = true, saver = true)))
    }

    @Test
    fun low_battery_outranks_saver_and_saver_outranks_normal() {
        assertEquals(PowerUi.Low(14), StatusBarMapper.powerOf(device(percent = 14, saver = true)))
        assertEquals(PowerUi.Saver, StatusBarMapper.powerOf(device(percent = 64, saver = true)))
    }

    @Test
    fun unknown_battery_level_never_reads_as_low() {
        assertEquals(PowerUi.Normal, StatusBarMapper.powerOf(device(percent = null)))
        assertEquals(PowerUi.Saver, StatusBarMapper.powerOf(device(percent = null, saver = true)))
    }

    @Test
    fun radio_link_states() {
        assertEquals(LinkState.Off, StatusBarMapper.linkOf(enabled = false, meshActive = true))
        assertEquals(LinkState.Off, StatusBarMapper.linkOf(enabled = null, meshActive = true))
        assertEquals(LinkState.Idle, StatusBarMapper.linkOf(enabled = true, meshActive = false))
        assertEquals(LinkState.Active, StatusBarMapper.linkOf(enabled = true, meshActive = true))
    }

    @Test
    fun full_mapping_of_a_running_mesh() {
        val link = running.copy(
            connectedEndpointIds = setOf("e1", "e2"),
            connectedDeviceIds = setOf("d1"),
            lastPeerContactAt = 42L,
        )
        val state = StatusBarMapper.map(device(bt = true, wifi = false), link, meshRunning, true, ghost = true)
        assertEquals(LinkState.Active, state.bluetooth)
        assertEquals(LinkState.Off, state.wifi)
        assertEquals(LinkState.Unavailable, state.tor)
        assertEquals(2, state.connectedCount)
        assertNull(state.override)
        assertEquals(BatteryImpact.High, state.impact)
        assertEquals(42L, state.lastContactAt)
        assertTrue(state.ghost)
    }

    @Test
    fun missing_permissions_override_everything_with_no_access() {
        val state = StatusBarMapper.map(device(), running, meshRunning, nearbyPermissionsGranted = false, ghost = false)
        assertEquals(ConnectivityOverride.NoAccess, state.override)
    }

    @Test
    fun mesh_off_when_nothing_runs_unless_starting() {
        val idle = ConnectivityState()
        assertEquals(ConnectivityOverride.MeshOff, StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Idle), true))
        assertEquals(ConnectivityOverride.MeshOff, StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Stopped), true))
        assertEquals(ConnectivityOverride.MeshOff, StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Failed("x")), true))
        assertEquals(ConnectivityOverride.MeshOff, StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Running), true))
    }

    @Test
    fun a_relay_android_paused_says_so_instead_of_mesh_off() {
        val idle = ConnectivityState()
        val paused = MeshStatus(MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED))
        val state = StatusBarMapper.map(device(), idle, paused, true, ghost = false)
        assertEquals(ConnectivityOverride.RelayPaused, state.override)
        // Any other failure is still "Mesh off"; no access and working radios still win.
        assertEquals(
            ConnectivityOverride.MeshOff,
            StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Failed(MeshPhase.REASON_START_TIMEOUT)), true),
        )
        assertEquals(ConnectivityOverride.NoAccess, StatusBarMapper.overrideOf(idle, paused, false))
        assertNull(StatusBarMapper.overrideOf(running, paused, true))
    }

    @Test
    fun starting_shows_the_starting_label_not_mesh_off() {
        val idle = ConnectivityState()
        val starting = StatusBarMapper.map(device(), idle, MeshStatus(MeshPhase.Starting), true, ghost = false)
        assertEquals(ConnectivityOverride.MeshStarting, starting.override)
        assertEquals(LinkState.Idle, starting.bluetooth)
        // Once a radio confirms, the glyphs come back even before the controller settles.
        assertNull(StatusBarMapper.overrideOf(ConnectivityState(isDiscovering = true), MeshStatus(MeshPhase.Starting), true))
        // No access still wins.
        assertEquals(ConnectivityOverride.NoAccess, StatusBarMapper.overrideOf(idle, MeshStatus(MeshPhase.Starting), false))
    }

    @Test
    fun radios_the_transport_reports_count_even_if_the_controller_is_idle() {
        val advertising = ConnectivityState(isAdvertising = true)
        assertNull(StatusBarMapper.overrideOf(advertising, MeshStatus(MeshPhase.Idle), true))
        val connectedOnly = ConnectivityState(connectedDeviceIds = setOf("d"))
        assertNull(StatusBarMapper.overrideOf(connectedOnly, MeshStatus(MeshPhase.Stopped), true))
    }

    @Test
    fun battery_impact_estimate() {
        assertEquals(BatteryImpact.Low, StatusBarMapper.impactOf(ConnectivityState()))
        assertEquals(BatteryImpact.Moderate, StatusBarMapper.impactOf(ConnectivityState(isDiscovering = true)))
        assertEquals(BatteryImpact.High, StatusBarMapper.impactOf(running))
    }
}
