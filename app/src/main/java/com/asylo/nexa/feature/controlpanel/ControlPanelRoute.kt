// ControlPanelRoute - Entry point of "Connectivity & power".
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Connectivity & power (blueprint 5.13; `ControlPanelScreen.kt`). Opened by a GlobalStatusBar tap
 * (single-top), the You row, or the Nearby radios-off banner.
 *
 * P5 builds:
 * - Mesh card: Visible · Scanning · n connected · n nearby (wavy while discovering);
 *   [Visible][Scanning] toggles (session-only, "Resets when NEXA restarts"); "Visible as ...".
 * - RADIOS: Bluetooth / Wi-Fi (panel API 29+) / Location (API <= 30) / Tor "Not available in this
 *   build" [Soon]. Missing permissions -> [onFixPermissions].
 * - CONNECTED NOW rows [Disconnect] -> row tap [onOpenPeer].
 * - POWER: battery %, profile, saver; Battery settings (ignore-optimisation list); Relay power
 *   profiles [Soon].
 * - RELAY QUEUE summary (Queued · Forwarded · Expired · Carrying) "See all" -> [onOpenRelayQueue].
 * - "Last contact with a peer" (owner-scoped `connectivity.lastPeerContactAt`); [Restart radios]
 *   (confirm "Drops current connections"; `MeshController.restartAll`).
 */
@Composable
fun ControlPanelRoute(
    onBack: () -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenRelayQueue: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_control_panel), onBack = onBack, modifier = modifier)
}
