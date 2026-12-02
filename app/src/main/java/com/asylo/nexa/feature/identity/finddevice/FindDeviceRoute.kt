// FindDeviceRoute - Entry point of "find this scanned device nearby" (no GlobalStatusBar).
package com.asylo.nexa.feature.identity.finddevice

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Find [deviceId] after a Connect scan (blueprint 5.12; `FindDeviceScreen.kt`).
 *
 * P5 builds:
 * - "Find device · Device 3F2A 91C0" (device-ID prefix, not a fingerprint);
 *   LinearWavyProgressIndicator "Looking for this phone nearby..." [Cancel].
 * - Cases: BLOCKED -> "You blocked this device" [Unblock] [Cancel]; already connected or
 *   connected via `ensureActiveConnection(id, 10s)` -> [onOpenChat] (the shell replaces this
 *   screen); Cancel cancels the job and does not open the chat.
 * - NotFound sheet: "Not identified nearby..." [Open Nearby] -> [onOpenNearby]
 *   [Save & message anyway] (warning; disabled in Trusted-only; `upsertPeerProfile(OPEN)`).
 * - Main-thread safe; no 8-dialog chain; device ID is never passed as an endpoint ID.
 *
 * @param onBack cancels the search and returns to the scanner's caller.
 * @param onOpenChat replaces this screen with Chat(deviceId).
 */
@Composable
fun FindDeviceRoute(
    deviceId: String,
    onBack: () -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    onOpenNearby: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_find_device), onBack = onBack, modifier = modifier)
}
