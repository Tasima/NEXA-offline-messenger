package com.asylo.nexa.feature.networking

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyMapperTest {

    private val running = MeshStatus(phase = MeshPhase.Running)
    private val radiosOn = DeviceStatus(bluetoothEnabled = true, wifiEnabled = true, locationEnabled = true)

    private fun inputs(
        discovered: Map<String, PeerEntity> = emptyMap(),
        contacts: Map<String, PeerProfile> = emptyMap(),
        link: ConnectivityState = ConnectivityState(isAdvertising = true, isDiscovering = true),
        mesh: MeshStatus = running,
        device: DeviceStatus = radiosOn,
        permission: PermissionStatus = PermissionStatus.Granted,
        attempts: Map<String, ConnectUi> = emptyMap(),
    ) = NearbyInputs(discovered, contacts, link, mesh, device, permission, attempts, SELF_ID, locationRequired = true)

    @Test
    fun sections_split_connected_in_range_unidentified_and_blocked_and_skip_self() {
        val discovered = mapOf(
            "e1" to endpoint("e1", "Thandi", deviceId = "d1"),
            "e2" to endpoint("e2", "Ben", deviceId = "d2"),
            "e3" to endpoint("e3", "Pixel 7"),
            "e4" to endpoint("e4", "Spammer", deviceId = "d4"),
            "e5" to endpoint("e5", "Me", deviceId = SELF_ID),
        )
        val contacts = mapOf(
            "d1" to profile("d1", "Thandi", PeerVisibility.TRUSTED, key(1)),
            "d4" to profile("d4", "Spammer", PeerVisibility.BLOCKED),
        )
        val link = ConnectivityState(isDiscovering = true, connectedEndpointIds = setOf("e1", "e4"), connectedDeviceIds = setOf("d1", "d4"))

        val state = NearbyMapper.map(inputs(discovered, contacts, link))

        assertEquals(listOf("d1"), state.connected.map { it.deviceId })
        assertEquals(TrustLevel.Trusted, state.connected.single().trust)
        assertEquals(listOf("d2"), state.inRange.map { it.deviceId })
        assertEquals(TrustLevel.Unverified, state.inRange.single().trust)
        assertEquals(listOf("e3"), state.unidentified.map { it.endpointId })
        assertNull(state.unidentified.single().trust)
        assertEquals(listOf("d4"), state.blocked.map { it.deviceId })
        assertNull(state.gate)
        assertFalse(state.blockedExpanded)
    }

    @Test
    fun a_device_on_two_endpoints_is_listed_once_preferring_the_connected_one() {
        val discovered = mapOf(
            "old" to endpoint("old", "Ben", deviceId = "d2"),
            "new" to endpoint("new", "Ben", deviceId = "d2"),
        )
        val link = ConnectivityState(isDiscovering = true, connectedEndpointIds = setOf("new"), connectedDeviceIds = setOf("d2"))
        val state = NearbyMapper.map(inputs(discovered, link = link))
        assertEquals(listOf("new"), state.connected.map { it.endpointId })
        assertTrue(state.inRange.isEmpty())
    }

    @Test
    fun connected_devices_without_a_discovered_endpoint_are_still_listed() {
        val link = ConnectivityState(isDiscovering = true, connectedDeviceIds = setOf("d9", SELF_ID))
        val state = NearbyMapper.map(inputs(link = link), resolveEndpoint = { "ep-$it" })
        assertEquals(listOf("device:d9"), state.connected.map { it.key })
        assertEquals("ep-d9", state.connected.single().endpointId)
    }

    @Test
    fun unresolved_connected_endpoint_reads_as_handshaking_and_attempts_override_it() {
        val discovered = mapOf("e3" to endpoint("e3", "Pixel"), "e4" to endpoint("e4", "Moto"))
        val link = ConnectivityState(isDiscovering = true, connectedEndpointIds = setOf("e3"))
        val state = NearbyMapper.map(inputs(discovered, link = link, attempts = mapOf("e4" to ConnectUi.TimedOut)))
        val byEndpoint = state.unidentified.associate { it.endpointId to it.connect }
        assertEquals(ConnectUi.Handshaking, byEndpoint["e3"])
        assertEquals(ConnectUi.TimedOut, byEndpoint["e4"])
    }

    @Test
    fun gate_priority_is_access_then_radios_then_location_then_mesh() {
        val denied = NearbyMapper.gate(inputs(permission = PermissionStatus.PermanentlyDenied), hasPeers = true)
        assertEquals(NearbyGate.PermissionsMissing(permanentlyDenied = true), denied)
        assertEquals(
            NearbyGate.PermissionsMissing(permanentlyDenied = false),
            NearbyMapper.gate(inputs(permission = PermissionStatus.NotRequested), hasPeers = false),
        )
        val btOff = radiosOn.copy(bluetoothEnabled = false, wifiEnabled = false)
        assertEquals(NearbyGate.RadiosOff(wifiOff = true), NearbyMapper.gate(inputs(device = btOff), hasPeers = true))
        val locationOff = radiosOn.copy(locationEnabled = false)
        assertEquals(NearbyGate.LocationOff, NearbyMapper.gate(inputs(device = locationOff), hasPeers = false))
        val notRequired = inputs(device = locationOff).copy(locationRequired = false)
        assertEquals(NearbyGate.Empty, NearbyMapper.gate(notRequired, hasPeers = false))
    }

    @Test
    fun a_relay_android_paused_replaces_even_a_listed_peer() {
        val paused = MeshStatus(MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED))
        val idle = ConnectivityState()
        assertEquals(NearbyGate.RelayPaused, NearbyMapper.gate(inputs(link = idle, mesh = paused), hasPeers = true))
        assertEquals(NearbyGate.RelayPaused, NearbyMapper.gate(inputs(link = idle, mesh = paused), hasPeers = false))
        // Access and radios still come first.
        assertEquals(
            NearbyGate.PermissionsMissing(permanentlyDenied = false),
            NearbyMapper.gate(inputs(permission = PermissionStatus.NotRequested, mesh = paused), hasPeers = true),
        )
        val btOff = radiosOn.copy(bluetoothEnabled = false)
        assertEquals(NearbyGate.RadiosOff(wifiOff = false), NearbyMapper.gate(inputs(device = btOff, mesh = paused), hasPeers = true))
    }

    @Test
    fun mesh_gates_only_apply_to_an_empty_list() {
        val idle = ConnectivityState()
        assertNull(NearbyMapper.gate(inputs(link = idle, mesh = MeshStatus(MeshPhase.Failed("x"))), hasPeers = true))
        assertEquals(NearbyGate.Failed, NearbyMapper.gate(inputs(link = idle, mesh = MeshStatus(MeshPhase.Failed("x"))), false))
        assertEquals(NearbyGate.Starting, NearbyMapper.gate(inputs(link = idle, mesh = MeshStatus(MeshPhase.Starting)), false))
        assertEquals(NearbyGate.NotScanning, NearbyMapper.gate(inputs(link = idle, mesh = MeshStatus(MeshPhase.Idle)), false))
        assertEquals(
            NearbyGate.ScanningPaused,
            NearbyMapper.gate(inputs(link = idle, mesh = running.copy(discoveryPaused = true)), false),
        )
        assertEquals(NearbyGate.Empty, NearbyMapper.gate(inputs(), hasPeers = false))
    }

    @Test
    fun mesh_card_shows_the_advertised_name_only_while_advertising() {
        val link = ConnectivityState(isAdvertising = true, isDiscovering = false, advertisedName = "ghost-3f2a91c01b")
        val device = DeviceStatus(isPowerSaveMode = true, bluetoothEnabled = true, wifiEnabled = false)
        val card = NearbyMapper.meshCard(inputs(link = link, device = device))
        assertEquals("ghost-3f2a91c01b", card.visibleAs)
        assertTrue(card.batterySaver)
        assertTrue(card.wifiOff)
        val hidden = NearbyMapper.meshCard(inputs(link = link.copy(isAdvertising = false), mesh = running.copy(advertisingPaused = true)))
        assertNull(hidden.visibleAs)
        assertTrue(hidden.advertisingPaused)
    }

    @Test
    fun labels_follow_the_identity_display_rules() {
        val fp = KeyFingerprint.of(key(3))
        val named = PeerLabels.of("d1", "Amara", key(3), key(3))
        assertEquals(UiText.Raw("Amara"), named.title)
        assertEquals(UiText.Raw(fp.short), named.subtitle)
        assertTrue(named.subtitleIsFingerprint)
        assertEquals(fp.hex, named.fingerprintHex)

        val ghost = PeerLabels.of("d2", "ghost-0a1b2c3d4e", key(3), key(3))
        assertEquals(UiText.Raw(fp.short), ghost.title)
        assertTrue(ghost.titleIsFingerprint)
        assertTrue(ghost.isGhost)
        assertEquals(UiText.Res(R.string.nearby_peer_ghost), ghost.subtitle)

        val noKey = PeerLabels.of("d3", "Ben", null, null)
        assertEquals(UiText.Res(R.string.nearby_peer_no_key), noKey.subtitle)

        val unknown = PeerLabels.of("3f2a91c0-1b2c-4d5e", null, null, null)
        assertEquals(UiText.Res(R.string.nearby_peer_device, "3F2A 91C0"), unknown.title)

        val unidentified = PeerLabels.unidentified("  ")
        assertEquals(UiText.Res(R.string.nearby_peer_unknown_name), unidentified.title)
        assertEquals(UiText.Res(R.string.nearby_peer_self_declared), unidentified.subtitle)
    }
}
