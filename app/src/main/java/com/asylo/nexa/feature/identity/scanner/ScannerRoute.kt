// ScannerRoute - Entry point of the in-app QR scanner (no GlobalStatusBar).
package com.asylo.nexa.feature.identity.scanner

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * QR scanner (blueprint 5.11; `ScannerScreen.kt`). Full-bleed: the shell hides the status bar.
 *
 * P5 builds:
 * - [X] "Scan a NEXA code" [torch] on a top scrim; Primary viewfinder brackets; outside Black
 *   60%; "Point at the QR code on their phone" (polite live region).
 * - `DecoratedBarcodeView` in AndroidView (QR only, decodeSingle, resume/pause with lifecycle),
 *   no beep, haptic tick on a hit, no frames persisted, result never logged; torch only with
 *   FEATURE_CAMERA_FLASH.
 * - Camera gate via `PermissionGate(PermissionGroup.Camera)`: Allow / Open settings / NoCamera
 *   ("Ask them to scan your code" [Show my code] -> [onShowMyCode]).
 * - Results: `QrPayload.parse` fails -> "Not a NEXA code" (resume after 2s); own ID -> "That's
 *   your own code"; otherwise [onDeviceScanned] (the shell replaces the scanner with FindDevice
 *   for Connect, or returns the result to VerifyPeer for verification).
 *
 * @param forVerification true when scanning to check a peer's device ID (Verify purpose).
 * @param onBack closes the scanner (release the camera).
 */
@Composable
fun ScannerRoute(
    forVerification: Boolean,
    onDeviceScanned: (deviceId: String) -> Unit,
    onBack: () -> Unit,
    onShowMyCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_scanner), onBack = onBack, modifier = modifier)
}
