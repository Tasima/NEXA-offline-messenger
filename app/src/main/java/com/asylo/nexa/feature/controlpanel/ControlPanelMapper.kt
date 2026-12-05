// ControlPanelMapper - Pure mapping from mesh, transport, device and relay state to the panel state.
package com.asylo.nexa.feature.controlpanel

import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.isRelayPaused
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.PeerLabels
import java.util.Locale

/** Every input the panel reads, as one snapshot. */
data class ControlPanelInputs(
    val mesh: MeshStatus = MeshStatus(),
    val link: ConnectivityState = ConnectivityState(),
    val discovered: Map<String, PeerEntity> = emptyMap(),
    val contacts: Map<String, PeerProfile> = emptyMap(),
    val device: DeviceStatus = DeviceStatus(),
    val queue: RelayQueueSnapshot = RelayQueueSnapshot(),
    val permissionGranted: Boolean = true,
    val selfDeviceId: String = "",
    val locationRequired: Boolean = false,
)

/** Rules are JVM-tested; the power thresholds match the GlobalStatusBar (20% low, 10% critical). */
object ControlPanelMapper {

    const val LOW_BATTERY_PERCENT = 20
    const val CRITICAL_BATTERY_PERCENT = 10

    fun map(inputs: ControlPanelInputs): ControlPanelUiState = ControlPanelUiState(
        mesh = meshSummary(inputs.mesh, inputs.link),
        permissionsMissing = !inputs.permissionGranted,
        bluetooth = radioOf(inputs.device.bluetoothEnabled),
        wifi = radioOf(inputs.device.wifiEnabled),
        location = if (inputs.locationRequired) radioOf(inputs.device.locationEnabled) else null,
        connected = connected(inputs),
        power = power(inputs.device),
        queue = queue(inputs.queue),
        lastContactAt = lastContact(inputs.link, inputs.contacts),
    )

    fun meshSummary(mesh: MeshStatus, link: ConnectivityState): MeshSummaryUi {
        val working = link.isAdvertising || link.isDiscovering
        val phase = when {
            working -> MeshPhaseUi.Running
            mesh.phase == MeshPhase.Starting -> MeshPhaseUi.Starting
            mesh.phase.isRelayPaused -> MeshPhaseUi.RelayPaused
            mesh.phase is MeshPhase.Failed -> MeshPhaseUi.Failed
            mesh.phase == MeshPhase.Running -> MeshPhaseUi.Running
            else -> MeshPhaseUi.Off
        }
        return MeshSummaryUi(
            phase = phase,
            advertising = link.isAdvertising,
            discovering = link.isDiscovering,
            advertisingPaused = mesh.advertisingPaused,
            discoveryPaused = mesh.discoveryPaused,
            connectedCount = maxOf(link.connectedEndpointIds.size, link.connectedDeviceIds.size),
            nearbyCount = link.discoveredEndpointCount,
            visibleAs = link.advertisedName?.takeIf { link.isAdvertising && it.isNotBlank() },
        )
    }

    fun radioOf(enabled: Boolean?): RadioState = when (enabled) {
        true -> RadioState.On
        false -> RadioState.Off
        null -> RadioState.Unknown
    }

    /** Identified devices first (by name), then links still exchanging keys. Self is never listed. */
    fun connected(inputs: ControlPanelInputs): List<ConnectedPeerUi> {
        val link = inputs.link
        val devices = link.connectedDeviceIds
            .filter { it != inputs.selfDeviceId }
            .map { deviceId ->
                val profile = inputs.contacts[deviceId]
                val entity = inputs.discovered.values.firstOrNull { it.deviceId == deviceId }
                ConnectedPeerUi(
                    key = deviceId,
                    deviceId = deviceId,
                    endpointId = entity?.endpointId,
                    label = PeerLabels.of(
                        deviceId = deviceId,
                        displayName = profile?.displayName ?: entity?.deviceDisplayName,
                        publicKey = profile?.publicKey ?: entity?.publicKey,
                        profileKey = profile?.publicKey,
                    ),
                )
            }
            .sortedBy { peer -> ((peer.label.title as? UiText.Raw)?.value ?: peer.key).lowercase(Locale.ROOT) }
        val identifying = link.connectedEndpointIds
            .filter { endpointId -> inputs.discovered[endpointId]?.deviceId == null }
            .sorted()
            .map { endpointId ->
                ConnectedPeerUi(
                    key = "endpoint:$endpointId",
                    deviceId = null,
                    endpointId = endpointId,
                    label = PeerLabels.unidentified(inputs.discovered[endpointId]?.endpointName),
                    identifying = true,
                )
            }
        return devices + identifying
    }

    fun power(device: DeviceStatus): PowerCardUi {
        val percent = device.batteryPercent
        val profile = when {
            device.isCharging -> PowerUi.Charging
            percent != null && percent <= CRITICAL_BATTERY_PERCENT -> PowerUi.Critical(percent)
            percent != null && percent <= LOW_BATTERY_PERCENT -> PowerUi.Low(percent)
            device.isPowerSaveMode -> PowerUi.Saver
            else -> PowerUi.Normal
        }
        return PowerCardUi(batteryPercent = percent, charging = device.isCharging, saver = device.isPowerSaveMode, profile = profile)
    }

    fun queue(snapshot: RelayQueueSnapshot): QueueSummaryUi = QueueSummaryUi(
        queued = snapshot.own.count { it.state == DeliveryState.QUEUED },
        forwarded = snapshot.own.count { it.state == DeliveryState.FORWARDED },
        carryingForOthers = snapshot.carryingForOthers,
    )

    /** Owner-scoped: the transport's last contact, else the newest stored handshake of this owner's peers. */
    fun lastContact(link: ConnectivityState, contacts: Map<String, PeerProfile>): Long? =
        link.lastPeerContactAt ?: contacts.values.mapNotNull { it.handshakeTimestamp }.maxOrNull()
}
