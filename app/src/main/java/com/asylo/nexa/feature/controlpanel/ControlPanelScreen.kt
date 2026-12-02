// ControlPanelScreen - Stateless "Connectivity & power": mesh, radios, connected phones, power, queue.
package com.asylo.nexa.feature.controlpanel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.RelativeTime
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.core.ui.rememberNow
import com.asylo.nexa.core.ui.spokenLabel
import com.asylo.nexa.feature.networking.PeerLabelUi

/** Test tag on the Connectivity & power screen root. */
const val CONTROL_PANEL_SCREEN_TAG = "control_panel_screen"

/** Navigation and system callbacks of [ControlPanelScreen]. */
class ControlPanelCallbacks(
    val onBack: () -> Unit = {},
    val onOpenPeer: (deviceId: String) -> Unit = {},
    val onOpenRelayQueue: () -> Unit = {},
    val onFixPermissions: () -> Unit = {},
    val onOpenPanel: (SystemPanel) -> Unit = {},
)

/** Connectivity & power (blueprint 5.13). */
@Composable
fun ControlPanelScreen(
    state: ControlPanelUiState,
    onAction: (ControlPanelAction) -> Unit,
    callbacks: ControlPanelCallbacks,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier = modifier.fillMaxSize().testTag(CONTROL_PANEL_SCREEN_TAG)) {
        Column(modifier = Modifier.fillMaxSize()) {
            NexaTopBar(title = stringResource(R.string.control_title), onNavigate = callbacks.onBack)
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset + 24.dp)) {
                item(key = "mesh") {
                    MeshPanelCard(
                        mesh = state.mesh,
                        permissionsMissing = state.permissionsMissing,
                        onSetVisible = { onAction(ControlPanelAction.SetVisible(it)) },
                        onSetScanning = { onAction(ControlPanelAction.SetScanning(it)) },
                        onFixPermissions = callbacks.onFixPermissions,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                radiosSection(state, callbacks.onOpenPanel)
                item(key = "connected_header") { SectionHeader(stringResource(R.string.control_section_connected)) }
                if (state.connected.isEmpty()) {
                    item(key = "connected_empty") { MutedLine(stringResource(R.string.control_connected_empty)) }
                } else {
                    items(state.connected, key = { "peer:${it.key}" }) { peer ->
                        val deviceId = peer.deviceId
                        ConnectedPeerRow(
                            peer = peer,
                            disconnecting = peer.key in state.disconnecting,
                            onDisconnect = { onAction(ControlPanelAction.Disconnect(peer.key)) },
                            onOpenPeer = deviceId?.let { { callbacks.onOpenPeer(it) } },
                        )
                    }
                }
                powerSection(state.power, callbacks.onOpenPanel)
                queueSection(state.queue, callbacks.onOpenRelayQueue)
                item(key = "last_contact") {
                    val now by rememberNow()
                    LastContactRow(
                        stringResource(R.string.control_last_contact, RelativeTime.of(state.lastContactAt, now).spokenLabel()),
                    )
                }
                item(key = "restart") {
                    NexaButton(
                        text = stringResource(R.string.control_restart),
                        onClick = { onAction(ControlPanelAction.RequestRestart) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        variant = NexaButtonVariant.Secondary,
                        enabled = !state.permissionsMissing,
                        loading = state.restarting,
                        leadingIcon = NexaIcons.Refresh,
                    )
                }
            }
        }
        NexaSnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
    if (state.confirmRestart) {
        NexaConfirmDialog(
            title = stringResource(R.string.control_restart_title),
            body = stringResource(R.string.control_restart_body),
            confirmLabel = stringResource(R.string.control_restart_confirm),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(ControlPanelAction.ConfirmRestart) },
            onDismiss = { onAction(ControlPanelAction.DismissRestart) },
            icon = NexaIcons.Refresh,
        )
    }
}

private fun LazyListScope.radiosSection(state: ControlPanelUiState, onOpenPanel: (SystemPanel) -> Unit) {
    item(key = "radios_header") { SectionHeader(stringResource(R.string.control_section_radios)) }
    item(key = "radio_bluetooth") {
        SettingsRow(
            title = stringResource(R.string.control_radio_bluetooth),
            icon = if (state.bluetooth == RadioState.Off) NexaIcons.BluetoothDisabled else NexaIcons.Bluetooth,
            trailing = SettingsTrailing.Value(radioLabel(state.bluetooth)),
            onClick = { onOpenPanel(SystemPanel.Bluetooth) },
        )
    }
    item(key = "radio_wifi") {
        SettingsRow(
            title = stringResource(R.string.control_radio_wifi),
            icon = if (state.wifi == RadioState.Off) NexaIcons.WifiOff else NexaIcons.Wifi,
            trailing = SettingsTrailing.Value(radioLabel(state.wifi)),
            onClick = { onOpenPanel(SystemPanel.Wifi) },
        )
    }
    state.location?.let { location ->
        item(key = "radio_location") {
            SettingsRow(
                title = stringResource(R.string.control_radio_location),
                subtitle = stringResource(R.string.control_radio_location_note),
                icon = if (location == RadioState.Off) NexaIcons.LocationOff else NexaIcons.LocationOn,
                trailing = SettingsTrailing.Value(radioLabel(location)),
                onClick = { onOpenPanel(SystemPanel.Location) },
            )
        }
    }
    item(key = "radio_tor") {
        SettingsRow(
            title = stringResource(R.string.control_radio_tor),
            subtitle = stringResource(R.string.control_radio_tor_body),
            icon = NexaIcons.LayersClear,
            notAvailable = true,
            // Not clickable, so merge the title, explanation and Soon badge into one TalkBack node.
            modifier = Modifier.semantics(mergeDescendants = true) { },
        )
    }
}

@Composable
private fun radioLabel(state: RadioState): String = stringResource(
    when (state) {
        RadioState.On -> R.string.control_radio_on
        RadioState.Off -> R.string.control_radio_off
        RadioState.Unknown -> R.string.control_radio_unknown
    },
)

private fun LazyListScope.powerSection(power: PowerCardUi, onOpenPanel: (SystemPanel) -> Unit) {
    item(key = "power_header") { SectionHeader(stringResource(R.string.control_section_power)) }
    item(key = "power_card") { PowerCard(power, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
    item(key = "power_battery_settings") {
        SettingsRow(
            title = stringResource(R.string.control_power_battery_settings),
            subtitle = stringResource(R.string.control_power_battery_settings_body),
            icon = NexaIcons.BatteryFull,
            trailing = SettingsTrailing.Chevron,
            onClick = { onOpenPanel(SystemPanel.BatteryOptimization) },
        )
    }
    item(key = "power_profiles") {
        SettingsRow(
            title = stringResource(R.string.control_power_profiles),
            subtitle = stringResource(R.string.control_power_profiles_body),
            icon = NexaIcons.Bolt,
            notAvailable = true,
            // Not clickable, so merge the title, explanation and Soon badge into one TalkBack node.
            modifier = Modifier.semantics(mergeDescendants = true) { },
        )
    }
}

private fun LazyListScope.queueSection(queue: QueueSummaryUi, onOpenRelayQueue: () -> Unit) {
    item(key = "queue_header") { SectionHeader(stringResource(R.string.control_section_queue)) }
    item(key = "queue_summary") {
        SettingsRow(
            title = stringResource(R.string.control_queue_summary, queue.queued, queue.forwarded, queue.expired),
            subtitle = pluralStringResource(R.plurals.control_queue_carrying, queue.carryingForOthers, queue.carryingForOthers),
            icon = NexaIcons.Schedule,
            trailing = SettingsTrailing.Value(stringResource(R.string.control_queue_see_all)),
            onClick = onOpenRelayQueue,
        )
    }
}

@Composable
private fun MutedLine(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = NexaTheme.colors.onSurfaceMuted,
    )
}

@NexaPreviews
@Composable
private fun ControlPanelScreenPreview() {
    val fp = "A1B2C3D4E5F607187F3A9C124B8E0D1F7F3A9C124B8E0D1F7F3A9C124B8E0D1F"
    NexaPreviewMatrix {
        ControlPanelScreen(
            state = ControlPanelUiState(
                mesh = MeshSummaryUi(MeshPhaseUi.Running, advertising = true, discovering = true, connectedCount = 1, nearbyCount = 5, visibleAs = "Amara"),
                bluetooth = RadioState.On,
                wifi = RadioState.Off,
                connected = listOf(
                    ConnectedPeerUi("d1", "d1", "e1", PeerLabelUi(UiText.Raw("Thandi"), false, UiText.Raw("A1B2 C3D4 E5F6 0718"), true, fp, false)),
                ),
                power = PowerCardUi(batteryPercent = 64, profile = PowerUi.Normal),
                queue = QueueSummaryUi(queued = 1, forwarded = 2, carryingForOthers = 3),
                lastContactAt = null,
            ),
            onAction = {},
            callbacks = ControlPanelCallbacks(),
            modifier = Modifier.fillMaxWidth().height(720.dp),
        )
    }
}
