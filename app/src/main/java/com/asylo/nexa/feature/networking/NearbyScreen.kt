// NearbyScreen - Stateless Nearby tab: mesh card, gates or peer sections, pull to refresh.
package com.asylo.nexa.feature.networking

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaSpinner
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.controlpanel.SystemPanel

/** Test tag on the Nearby screen root. */
const val NEARBY_SCREEN_TAG = "nearby_screen"

/** Navigation and system callbacks of [NearbyScreen]; every one is a plain lambda (previewable). */
class NearbyCallbacks(
    val onOpenChat: (deviceId: String) -> Unit = {},
    val onOpenPeer: (deviceId: String) -> Unit = {},
    val onOpenScanner: () -> Unit = {},
    val onOpenControlPanel: () -> Unit = {},
    val onShowMyCode: () -> Unit = {},
    val onFixPermissions: () -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onOpenPanel: (SystemPanel) -> Unit = {},
)

/**
 * Nearby tab (blueprint 5.9). Pull-to-refresh and the refresh action only restart discovery.
 * The mesh card always shows; a [NearbyGate] replaces the peer sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyScreen(
    state: NearbyUiState,
    onAction: (NearbyAction) -> Unit,
    callbacks: NearbyCallbacks,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize().testTag(NEARBY_SCREEN_TAG)) {
        Column(modifier = Modifier.fillMaxSize()) {
            NexaTopBar(
                title = stringResource(R.string.nearby_title),
                navigation = NexaTopBarNavigation.None,
                actions = {
                    IconButton(onClick = callbacks.onOpenScanner) {
                        NexaIcon(NexaIcons.QrCodeScanner, stringResource(R.string.nearby_action_scan))
                    }
                    IconButton(onClick = { onAction(NearbyAction.Refresh) }, enabled = !state.isRefreshing) {
                        NexaIcon(NexaIcons.Refresh, stringResource(R.string.nearby_action_refresh))
                    }
                },
            )
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { onAction(NearbyAction.Refresh) },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item(key = "mesh") {
                        MeshCard(state.mesh, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    val gate = state.gate
                    if (gate != null) {
                        item(key = "gate") { NearbyGateBody(gate, onAction, callbacks) }
                    } else {
                        peerSections(state, onAction, callbacks)
                    }
                }
            }
        }
        NexaSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}

private fun LazyListScope.peerSections(state: NearbyUiState, onAction: (NearbyAction) -> Unit, callbacks: NearbyCallbacks) {
    section("connected", R.string.nearby_section_connected, state.connected, NearbyRowKind.Connected, onAction, callbacks)
    section("in_range", R.string.nearby_section_in_range, state.inRange, NearbyRowKind.InRange, onAction, callbacks)
    if (state.unidentified.isNotEmpty()) {
        section("unidentified", R.string.nearby_section_unidentified, state.unidentified, NearbyRowKind.Unidentified, onAction, callbacks)
        item(key = "unidentified_note") {
            Text(
                text = stringResource(R.string.nearby_unidentified_note),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = NexaTheme.colors.onSurfaceMuted,
            )
        }
    }
    if (state.blocked.isNotEmpty()) {
        item(key = "blocked_header") {
            BlockedHeader(state.blocked.size, state.blockedExpanded, onToggle = { onAction(NearbyAction.ToggleBlocked) })
        }
        if (state.blockedExpanded) {
            rows("blocked", state.blocked, NearbyRowKind.Blocked, onAction, callbacks)
        }
    }
}

private fun LazyListScope.section(
    id: String,
    @StringRes title: Int,
    peers: List<NearbyPeerUi>,
    kind: NearbyRowKind,
    onAction: (NearbyAction) -> Unit,
    callbacks: NearbyCallbacks,
) {
    if (peers.isEmpty()) return
    item(key = "header_$id") { SectionHeader(stringResource(title)) }
    rows(id, peers, kind, onAction, callbacks)
}

private fun LazyListScope.rows(
    id: String,
    peers: List<NearbyPeerUi>,
    kind: NearbyRowKind,
    onAction: (NearbyAction) -> Unit,
    callbacks: NearbyCallbacks,
) {
    items(peers, key = { "$id:${it.key}" }) { peer ->
        val endpoint = peer.endpointId
        val device = peer.deviceId
        NearbyPeerRow(
            peer = peer,
            kind = kind,
            onConnect = { endpoint?.let { onAction(NearbyAction.Connect(it)) } },
            onCancel = { endpoint?.let { onAction(NearbyAction.CancelConnect(it)) } },
            onMessage = { device?.let(callbacks.onOpenChat) },
            onOpenPeer = device?.let { { callbacks.onOpenPeer(it) } },
        )
    }
}

/** The body that replaces the peer list for each [NearbyGate]. */
@Composable
private fun NearbyGateBody(gate: NearbyGate, onAction: (NearbyAction) -> Unit, callbacks: NearbyCallbacks) {
    val modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    when (gate) {
        is NearbyGate.PermissionsMissing -> GateState(
            icon = NexaIcons.Radar,
            title = R.string.nearby_gate_permissions_title,
            body = if (gate.permanentlyDenied) R.string.nearby_gate_permissions_denied_body else R.string.nearby_gate_permissions_body,
            modifier = modifier,
        ) {
            if (gate.permanentlyDenied) {
                NexaButton(stringResource(R.string.nearby_gate_open_settings), callbacks.onOpenAppSettings)
            } else {
                NexaButton(stringResource(R.string.nearby_gate_allow), callbacks.onFixPermissions)
            }
        }
        is NearbyGate.RadiosOff -> GateState(
            icon = NexaIcons.BluetoothDisabled,
            title = R.string.nearby_gate_radios_title,
            body = if (gate.wifiOff) R.string.nearby_gate_radios_wifi_body else R.string.nearby_gate_radios_body,
            modifier = modifier,
        ) {
            NexaButton(stringResource(R.string.nearby_gate_bluetooth_settings), { callbacks.onOpenPanel(SystemPanel.Bluetooth) })
            if (gate.wifiOff) {
                NexaButton(
                    stringResource(R.string.nearby_gate_wifi_settings),
                    { callbacks.onOpenPanel(SystemPanel.Wifi) },
                    variant = NexaButtonVariant.Secondary,
                )
            }
            NexaButton(stringResource(R.string.nearby_gate_connectivity), callbacks.onOpenControlPanel, variant = NexaButtonVariant.Text)
        }
        NearbyGate.LocationOff -> GateState(
            icon = NexaIcons.LocationOff,
            title = R.string.nearby_gate_location_title,
            body = R.string.nearby_gate_location_body,
            modifier = modifier,
        ) {
            NexaButton(stringResource(R.string.nearby_gate_location_settings), { callbacks.onOpenPanel(SystemPanel.Location) })
        }
        NearbyGate.Starting -> GateState(NexaIcons.Radar, R.string.nearby_gate_starting_title, null, modifier) {
            NexaSpinner(size = 24.dp, color = NexaTheme.colors.primary)
        }
        NearbyGate.Failed -> GateState(NexaIcons.Warning, R.string.nearby_gate_failed_title, R.string.nearby_gate_failed_body, modifier) {
            NexaButton(stringResource(R.string.nearby_gate_retry), { onAction(NearbyAction.RetryMesh) })
        }
        NearbyGate.RelayPaused -> GateState(NexaIcons.Warning, R.string.mesh_relay_paused, R.string.mesh_relay_paused_reason, modifier) {
            NexaButton(stringResource(R.string.mesh_restart), { onAction(NearbyAction.RetryMesh) })
        }
        NearbyGate.NotScanning -> GateState(NexaIcons.Radar, R.string.nearby_gate_not_scanning_title, R.string.nearby_gate_not_scanning_body, modifier) {
            NexaButton(stringResource(R.string.nearby_gate_start_scanning), { onAction(NearbyAction.StartScanning) })
        }
        NearbyGate.ScanningPaused -> GateState(NexaIcons.Radar, R.string.nearby_gate_paused_title, R.string.nearby_gate_paused_body, modifier) {
            NexaButton(stringResource(R.string.nearby_gate_start_scanning), { onAction(NearbyAction.StartScanning) })
        }
        NearbyGate.Empty -> GateState(NexaIcons.Radar, R.string.nearby_gate_empty_title, R.string.nearby_gate_empty_body, modifier) {
            NexaButton(stringResource(R.string.nearby_gate_show_code), callbacks.onShowMyCode, variant = NexaButtonVariant.Secondary)
            NexaButton(stringResource(R.string.nearby_gate_scan_code), callbacks.onOpenScanner, variant = NexaButtonVariant.Secondary)
        }
    }
}

@Composable
private fun GateState(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes body: Int?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    EmptyState(
        icon = icon,
        title = stringResource(title),
        modifier = modifier,
        body = body?.let { stringResource(it) },
        action = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { actions() }
        },
    )
}

private val PREVIEW_HEIGHT = 640.dp

@NexaPreviews
@Composable
private fun NearbyScreenPreview() {
    val fp = "7F3A9C124B8E0D1F7F3A9C124B8E0D1F7F3A9C124B8E0D1F7F3A9C124B8E0D1F"
    fun label(name: String) = PeerLabelUi(UiText.Raw(name), false, UiText.Raw("7F3A 9C12 4B8E 0D1F"), true, fp, false, fp)
    NexaPreviewMatrix {
        NearbyScreen(
            state = NearbyUiState(
                mesh = MeshCardUi(visibleAs = "Amara Okafor", advertising = true, discovering = true, batterySaver = true),
                connected = listOf(NearbyPeerUi("a", "a", "d1", label("Thandi"), TrustLevel.Trusted)),
                inRange = listOf(NearbyPeerUi("b", "b", "d2", label("Ben K."), TrustLevel.Unverified, ConnectUi.Requesting)),
                unidentified = listOf(NearbyPeerUi("c", "c", null, PeerLabels.unidentified("Pixel 7"), null, ConnectUi.TimedOut)),
                blocked = listOf(NearbyPeerUi("d", "d", "d4", label("Spam"), TrustLevel.Blocked)),
            ),
            onAction = {},
            callbacks = NearbyCallbacks(),
            modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT),
        )
    }
}

@NexaPreviews
@Composable
private fun NearbyGatePreview() {
    NexaPreviewMatrix {
        NearbyScreen(
            state = NearbyUiState(gate = NearbyGate.Empty, mesh = MeshCardUi(visibleAs = "ghost-3f2a91c01b", advertising = true, discovering = true)),
            onAction = {},
            callbacks = NearbyCallbacks(),
            modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT),
        )
    }
}
