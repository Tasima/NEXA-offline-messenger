// StatusBarMapper - Pure mapping from domain state to the GlobalStatusBar's UI state.
package com.asylo.nexa.shell

import com.asylo.nexa.core.designsystem.component.statusbar.BatteryImpact
import com.asylo.nexa.core.designsystem.component.statusbar.ConnectivityOverride
import com.asylo.nexa.core.designsystem.component.statusbar.LinkState
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.designsystem.component.statusbar.StatusBarState
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.isRelayPaused

/**
 * Rules (JVM-tested):
 * - Power: Charging wins; then Critical (<= 10%) and Low (<= 20%) on battery; then Saver; else
 *   Normal. Unknown battery level never reads as low.
 * - Radios: a disabled or unknown radio is Off; an enabled one is Active while the mesh advertises
 *   or discovers, otherwise Idle. Tor is always Unavailable (not in this build).
 * - Override: missing Nearby permissions -> NoAccess; otherwise none while the mesh advertises,
 *   discovers or is connected; MeshStarting while the controller waits for the radios to confirm
 *   (so a cold start or Restart radios never flashes "Mesh off"); RelayPaused when Android stopped
 *   the relay's service (MeshPhase.REASON_RELAY_PAUSED); else MeshOff (failed, stopped, or running
 *   with no radio work). Connectivity is read from the transport, so radios it reports working
 *   count even while the controller is idle or stopped.
 * - Battery impact is an estimate: Low with no radio work, Moderate with one of advertising /
 *   discovery, High with both.
 */
object StatusBarMapper {

    const val LOW_BATTERY_PERCENT = 20
    const val CRITICAL_BATTERY_PERCENT = 10

    fun map(
        device: DeviceStatus,
        connectivity: ConnectivityState,
        mesh: MeshStatus,
        nearbyPermissionsGranted: Boolean,
        ghost: Boolean,
    ): StatusBarState {
        val meshActive = connectivity.isAdvertising || connectivity.isDiscovering
        return StatusBarState(
            power = powerOf(device),
            ghost = ghost,
            bluetooth = linkOf(device.bluetoothEnabled, meshActive),
            wifi = linkOf(device.wifiEnabled, meshActive),
            tor = LinkState.Unavailable,
            connectedCount = connectedCountOf(connectivity),
            override = overrideOf(connectivity, mesh, nearbyPermissionsGranted),
            impact = impactOf(connectivity),
            lastContactAt = connectivity.lastPeerContactAt,
        )
    }

    fun powerOf(device: DeviceStatus): PowerUi {
        val percent = device.batteryPercent
        return when {
            device.isCharging -> PowerUi.Charging
            percent != null && percent <= CRITICAL_BATTERY_PERCENT -> PowerUi.Critical(percent)
            percent != null && percent <= LOW_BATTERY_PERCENT -> PowerUi.Low(percent)
            device.isPowerSaveMode -> PowerUi.Saver
            else -> PowerUi.Normal
        }
    }

    fun linkOf(enabled: Boolean?, meshActive: Boolean): LinkState = when {
        enabled != true -> LinkState.Off
        meshActive -> LinkState.Active
        else -> LinkState.Idle
    }

    fun connectedCountOf(connectivity: ConnectivityState): Int =
        maxOf(connectivity.connectedEndpointIds.size, connectivity.connectedDeviceIds.size)

    fun overrideOf(
        connectivity: ConnectivityState,
        mesh: MeshStatus,
        nearbyPermissionsGranted: Boolean,
    ): ConnectivityOverride? {
        if (!nearbyPermissionsGranted) return ConnectivityOverride.NoAccess
        val working = connectivity.isAdvertising || connectivity.isDiscovering ||
            connectedCountOf(connectivity) > 0
        return when {
            working -> null
            mesh.phase == MeshPhase.Starting -> ConnectivityOverride.MeshStarting
            mesh.phase.isRelayPaused -> ConnectivityOverride.RelayPaused
            else -> ConnectivityOverride.MeshOff
        }
    }

    fun impactOf(connectivity: ConnectivityState): BatteryImpact {
        val activeRadioWork = listOf(connectivity.isAdvertising, connectivity.isDiscovering).count { it }
        return when (activeRadioWork) {
            0 -> BatteryImpact.Low
            1 -> BatteryImpact.Moderate
            else -> BatteryImpact.High
        }
    }
}
