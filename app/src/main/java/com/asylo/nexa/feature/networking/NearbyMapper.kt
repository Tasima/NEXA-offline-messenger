// NearbyMapper - Pure mapping from transport, mesh and device state to the Nearby UI state.
package com.asylo.nexa.feature.networking

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.isRelayPaused
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.ui.UiText
import java.util.Locale

/** A snapshot of every input the Nearby tab reads. */
data class NearbyInputs(
    val discovered: Map<String, PeerEntity> = emptyMap(),
    val contacts: Map<String, PeerProfile> = emptyMap(),
    val link: ConnectivityState = ConnectivityState(),
    val mesh: MeshStatus = MeshStatus(),
    val device: DeviceStatus = DeviceStatus(),
    val permission: PermissionStatus = PermissionStatus.Granted,
    /** Running connect attempts by endpoint ID (Requesting / Handshaking / Failed / TimedOut). */
    val attempts: Map<String, ConnectUi> = emptyMap(),
    val selfDeviceId: String = "",
    val locationRequired: Boolean = false,
)

/** The four peer sections. */
data class NearbySections(
    val connected: List<NearbyPeerUi> = emptyList(),
    val inRange: List<NearbyPeerUi> = emptyList(),
    val unidentified: List<NearbyPeerUi> = emptyList(),
    val blocked: List<NearbyPeerUi> = emptyList(),
) {
    val isEmpty: Boolean get() = connected.isEmpty() && inRange.isEmpty() && unidentified.isEmpty() && blocked.isEmpty()
}

/**
 * Rules (JVM-tested):
 * - This device is never listed.
 * - An endpoint without a device ID is NOT IDENTIFIED (its name is self-declared); while it is
 *   connected but unresolved it reads as Handshaking.
 * - An identified device is BLOCKED (never offered a Connect), CONNECTED, or IN RANGE.
 * - A device seen on two endpoints is listed once, preferring the connected endpoint.
 * - Connected devices with no discovered endpoint are still listed under CONNECTED.
 */
object NearbyMapper {

    fun map(
        inputs: NearbyInputs,
        blockedExpanded: Boolean = false,
        refreshing: Boolean = false,
        resolveEndpoint: (deviceId: String) -> String? = { null },
    ): NearbyUiState {
        val sections = sections(inputs, resolveEndpoint)
        return NearbyUiState(
            gate = gate(inputs, hasPeers = !sections.isEmpty),
            mesh = meshCard(inputs),
            connected = sections.connected,
            inRange = sections.inRange,
            unidentified = sections.unidentified,
            blocked = sections.blocked,
            blockedExpanded = blockedExpanded,
            isRefreshing = refreshing,
        )
    }

    fun sections(inputs: NearbyInputs, resolveEndpoint: (String) -> String? = { null }): NearbySections {
        val link = inputs.link
        val connected = mutableListOf<NearbyPeerUi>()
        val inRange = mutableListOf<NearbyPeerUi>()
        val unidentified = mutableListOf<NearbyPeerUi>()
        val blocked = mutableListOf<NearbyPeerUi>()
        val seenDevices = mutableSetOf<String>()

        fun isConnected(endpointId: String, deviceId: String?) =
            endpointId in link.connectedEndpointIds || (deviceId != null && deviceId in link.connectedDeviceIds)

        // A connected endpoint first, then any endpoint of a connected device, then the rest.
        val ordered = inputs.discovered.entries.sortedByDescending { (endpointId, peer) ->
            when {
                endpointId in link.connectedEndpointIds -> 2
                isConnected(endpointId, peer.deviceId) -> 1
                else -> 0
            }
        }
        for ((endpointId, peer) in ordered) {
            val deviceId = peer.deviceId
            val linked = isConnected(endpointId, deviceId)
            if (deviceId == null) {
                val connect = inputs.attempts[endpointId] ?: if (linked) ConnectUi.Handshaking else ConnectUi.Idle
                unidentified += NearbyPeerUi(
                    key = endpointId,
                    endpointId = endpointId,
                    deviceId = null,
                    label = PeerLabels.unidentified(peer.endpointName),
                    trust = null,
                    connect = connect,
                    lastSeenAt = peer.lastSeenMillis,
                )
                continue
            }
            if (deviceId == inputs.selfDeviceId || !seenDevices.add(deviceId)) continue
            val profile = inputs.contacts[deviceId]
            val row = identifiedRow(endpointId, endpointId, deviceId, profile, peer, peer.lastSeenMillis)
            when {
                profile?.visibility == PeerVisibility.BLOCKED -> blocked += row
                linked -> connected += row
                else -> inRange += row.copy(connect = inputs.attempts[endpointId] ?: ConnectUi.Idle)
            }
        }
        for (deviceId in link.connectedDeviceIds) {
            if (deviceId == inputs.selfDeviceId || !seenDevices.add(deviceId)) continue
            val profile = inputs.contacts[deviceId]
            val row = identifiedRow("device:$deviceId", resolveEndpoint(deviceId), deviceId, profile, null, null)
            if (profile?.visibility == PeerVisibility.BLOCKED) blocked += row else connected += row
        }
        return NearbySections(
            connected = connected.sortedBy(::sortKey),
            inRange = inRange.sortedBy(::sortKey),
            unidentified = unidentified.sortedBy(::sortKey),
            blocked = blocked.sortedBy(::sortKey),
        )
    }

    /**
     * Gate priority: access, radios, location, a relay Android paused, then (only with an empty
     * list) mesh state. A paused relay replaces the list too: its radios are off, so nothing listed
     * can connect until the restart.
     */
    fun gate(inputs: NearbyInputs, hasPeers: Boolean): NearbyGate? {
        val device = inputs.device
        val mesh = inputs.mesh
        return when {
            inputs.permission != PermissionStatus.Granted ->
                NearbyGate.PermissionsMissing(permanentlyDenied = inputs.permission == PermissionStatus.PermanentlyDenied)
            device.bluetoothEnabled == false -> NearbyGate.RadiosOff(wifiOff = device.wifiEnabled == false)
            inputs.locationRequired && device.locationEnabled == false -> NearbyGate.LocationOff
            mesh.phase.isRelayPaused -> NearbyGate.RelayPaused
            hasPeers -> null
            mesh.discoveryPaused -> NearbyGate.ScanningPaused
            inputs.link.isDiscovering -> NearbyGate.Empty
            mesh.phase == MeshPhase.Starting -> NearbyGate.Starting
            mesh.phase is MeshPhase.Failed -> NearbyGate.Failed
            else -> NearbyGate.NotScanning
        }
    }

    fun meshCard(inputs: NearbyInputs): MeshCardUi {
        val link = inputs.link
        val device = inputs.device
        return MeshCardUi(
            visibleAs = link.advertisedName?.takeIf { link.isAdvertising && it.isNotBlank() },
            advertising = link.isAdvertising,
            advertisingPaused = inputs.mesh.advertisingPaused,
            discovering = link.isDiscovering,
            discoveryPaused = inputs.mesh.discoveryPaused,
            batterySaver = device.isPowerSaveMode,
            wifiOff = device.wifiEnabled == false && device.bluetoothEnabled != false,
        )
    }

    fun trustOf(visibility: PeerVisibility?): TrustLevel = when (visibility) {
        PeerVisibility.TRUSTED -> TrustLevel.Trusted
        PeerVisibility.BLOCKED -> TrustLevel.Blocked
        PeerVisibility.OPEN, null -> TrustLevel.Unverified
    }

    private fun identifiedRow(
        key: String,
        endpointId: String?,
        deviceId: String,
        profile: PeerProfile?,
        peer: PeerEntity?,
        lastSeenAt: Long?,
    ) = NearbyPeerUi(
        key = key,
        endpointId = endpointId,
        deviceId = deviceId,
        label = PeerLabels.of(
            deviceId = deviceId,
            displayName = profile?.displayName ?: peer?.deviceDisplayName,
            publicKey = profile?.publicKey ?: peer?.publicKey,
            profileKey = profile?.publicKey,
        ),
        trust = trustOf(profile?.visibility),
        lastSeenAt = lastSeenAt,
    )

    private fun sortKey(row: NearbyPeerUi): String {
        val title = (row.label.title as? UiText.Raw)?.value ?: row.deviceId ?: row.key
        return title.lowercase(Locale.ROOT)
    }
}
