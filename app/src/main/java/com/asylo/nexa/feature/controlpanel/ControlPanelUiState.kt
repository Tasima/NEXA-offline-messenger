// ControlPanelUiState - UI state, actions and events of "Connectivity & power" (blueprint 5.13).
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.PeerLabelUi

@Immutable
data class ControlPanelUiState(
    val mesh: MeshSummaryUi = MeshSummaryUi(),
    val permissionsMissing: Boolean = false,
    val bluetooth: RadioState = RadioState.Unknown,
    val wifi: RadioState = RadioState.Unknown,
    /** Only on API <= 30, where Nearby discovery needs the location provider. */
    val location: RadioState? = null,
    val connected: List<ConnectedPeerUi> = emptyList(),
    val power: PowerCardUi = PowerCardUi(),
    val queue: QueueSummaryUi = QueueSummaryUi(),
    /** Owner-scoped last handshake or heartbeat; null when there was none. */
    val lastContactAt: Long? = null,
    val confirmRestart: Boolean = false,
    val restarting: Boolean = false,
    /** Row keys whose Disconnect is in flight. */
    val disconnecting: Set<String> = emptySet(),
)

/** A radio as NEXA can read it; Unknown when Android does not tell us (no permission). */
enum class RadioState { On, Off, Unknown }

/** Overall mesh state for the summary line; [RelayPaused] when Android stopped the relay's service. */
enum class MeshPhaseUi { Off, Starting, Running, Failed, RelayPaused }

/**
 * @property advertisingPaused / [discoveryPaused] the session-only toggles (reset on restart).
 * @property visibleAs the name other phones see while advertising.
 */
@Immutable
data class MeshSummaryUi(
    val phase: MeshPhaseUi = MeshPhaseUi.Off,
    val advertising: Boolean = false,
    val discovering: Boolean = false,
    val advertisingPaused: Boolean = false,
    val discoveryPaused: Boolean = false,
    val connectedCount: Int = 0,
    val nearbyCount: Int = 0,
    val visibleAs: String? = null,
)

/**
 * A connected phone. [identifying] rows have a link but no device ID yet (handshake pending), so
 * they cannot open PeerDetail.
 */
@Immutable
data class ConnectedPeerUi(
    val key: String,
    val deviceId: String?,
    val endpointId: String?,
    val label: PeerLabelUi,
    val identifying: Boolean = false,
)

@Immutable
data class PowerCardUi(
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val saver: Boolean = false,
    val profile: PowerUi = PowerUi.Normal,
)

/**
 * The signed-in user's queued and forwarded bundles plus the carried count. No "Expired" count:
 * the DTN layer drops a bundle from its pending list when it expires, so the snapshot never holds
 * one and the number would always read 0.
 */
@Immutable
data class QueueSummaryUi(
    val queued: Int = 0,
    val forwarded: Int = 0,
    val carryingForOthers: Int = 0,
)

sealed interface ControlPanelAction {
    data class SetVisible(val visible: Boolean) : ControlPanelAction
    data class SetScanning(val scanning: Boolean) : ControlPanelAction
    data class Disconnect(val key: String) : ControlPanelAction
    data object RequestRestart : ControlPanelAction
    data object ConfirmRestart : ControlPanelAction
    data object DismissRestart : ControlPanelAction
    data class PermissionChanged(val granted: Boolean) : ControlPanelAction
}

sealed interface ControlPanelEvent {
    data class ShowMessage(val text: UiText) : ControlPanelEvent
}
