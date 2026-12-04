// NearbyUiState - UI state, actions and one-shot events of the Nearby tab (blueprint 5.9).
package com.asylo.nexa.feature.networking

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.ui.UiText

/**
 * Everything the Nearby screen renders. When [gate] is set it replaces the peer sections (the
 * mesh card stays on top).
 */
@Immutable
data class NearbyUiState(
    val gate: NearbyGate? = null,
    val mesh: MeshCardUi = MeshCardUi(),
    val connected: List<NearbyPeerUi> = emptyList(),
    val inRange: List<NearbyPeerUi> = emptyList(),
    val unidentified: List<NearbyPeerUi> = emptyList(),
    val blocked: List<NearbyPeerUi> = emptyList(),
    val blockedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
) {
    val hasPeers: Boolean
        get() = connected.isNotEmpty() || inRange.isNotEmpty() || unidentified.isNotEmpty() || blocked.isNotEmpty()
}

/** What stops the list from being useful, in priority order (blueprint 5.9 "Gates"). */
@Immutable
sealed interface NearbyGate {
    /** [PermissionStatus.PermanentlyDenied] can only be fixed in app settings. */
    data class PermissionsMissing(val permanentlyDenied: Boolean) : NearbyGate
    data class RadiosOff(val wifiOff: Boolean) : NearbyGate
    /** API <= 30 only: Nearby discovery needs the location provider on. */
    data object LocationOff : NearbyGate
    data object Starting : NearbyGate
    data object Failed : NearbyGate
    /** Android stopped the relay's service (Android 15+ time limit); Restart resumes it. */
    data object RelayPaused : NearbyGate
    data object NotScanning : NearbyGate
    data object ScanningPaused : NearbyGate
    data object Empty : NearbyGate
}

/** The "Visible as ..." card at the top of the tab. */
@Immutable
data class MeshCardUi(
    /** The name other phones see while advertising (a Ghost sees its ghost- handle). */
    val visibleAs: String? = null,
    val advertising: Boolean = false,
    val advertisingPaused: Boolean = false,
    val discovering: Boolean = false,
    val discoveryPaused: Boolean = false,
    val batterySaver: Boolean = false,
    val wifiOff: Boolean = false,
)

/**
 * One row. [key] is stable for the LazyColumn (the endpoint ID, or `device:<id>` for a connected
 * device without a discovered endpoint).
 *
 * @property trust null for endpoints that have not identified themselves.
 * @property lastSeenAt shown as "Last seen 2m" once it is older than a minute.
 */
@Immutable
data class NearbyPeerUi(
    val key: String,
    val endpointId: String?,
    val deviceId: String?,
    val label: PeerLabelUi,
    val trust: TrustLevel?,
    val connect: ConnectUi = ConnectUi.Idle,
    val lastSeenAt: Long? = null,
)

/** Per-row connect state machine (blueprint 5.9). */
enum class ConnectUi {
    Idle,
    Requesting,
    /** Endpoint connected, device ID not resolved yet. */
    Handshaking,
    Failed,
    TimedOut,
    ;

    val inProgress: Boolean get() = this == Requesting || this == Handshaking
}

sealed interface NearbyAction {
    data class Connect(val endpointId: String) : NearbyAction
    data class CancelConnect(val endpointId: String) : NearbyAction
    data object Refresh : NearbyAction
    data object ToggleBlocked : NearbyAction
    data object StartScanning : NearbyAction
    data object RetryMesh : NearbyAction
    data class PermissionChanged(val status: PermissionStatus) : NearbyAction
}

sealed interface NearbyEvent {
    data class OpenChat(val deviceId: String) : NearbyEvent
    data class ShowMessage(val text: UiText) : NearbyEvent
}
