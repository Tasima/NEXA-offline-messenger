// NearbyRoute - Entry point of the Nearby tab (discovery and connections).
package com.asylo.nexa.feature.networking

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Nearby tab root (blueprint 5.9; `NearbyScreen.kt`). Back returns to Chats (shell rule).
 *
 * P5 builds:
 * - Top bar "Nearby" with [qr_code_scanner] -> [onOpenScanner] and [refresh] (restarts discovery
 *   only: `MeshController.restartDiscovery()`); PullToRefreshBox.
 * - Mesh card: "Visible as ..." (Ghost: ghost-...), Discoverable / Scanning,
 *   LinearWavyProgressIndicator while discovering (static when reduced), battery-saver note.
 * - Sections CONNECTED ([Message] -> [onOpenChat]), IN RANGE ([Connect] state machine: Idle ->
 *   Requesting -> Handshaking -> Connected (open chat) | Failed | TimedOut 10s; Cancel),
 *   NOT IDENTIFIED (self-declared names), BLOCKED (collapsed; row -> [onOpenPeer]).
 * - Gates replacing the list: PermissionsMissing [Allow] -> [onFixPermissions] / Open settings;
 *   RadiosOff -> [onOpenControlPanel] or system panels; LocationOff (API <= 30); Starting;
 *   Failed [Retry]; Empty "Looking for NEXA devices..." [Show my code] -> [onShowMyCode]
 *   [Scan a code] -> [onOpenScanner]; ScanningPaused [Start scanning].
 * - Data: discoveredPeers + peerContacts + connectivity + events (no polling, no runBlocking,
 *   no 120s radio restart loop); exclude self; blocked peers never auto-connect.
 */
@Composable
fun NearbyRoute(
    onOpenChat: (peerId: String) -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenControlPanel: () -> Unit,
    onShowMyCode: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_nearby), onBack = null, modifier = modifier)
}
