// VerifyPeerRoute - Entry point of the in-person fingerprint comparison.
package com.asylo.nexa.feature.peers

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Verify [peerId] by comparing codes (blueprint 5.8; `VerifyPeerScreen.kt`).
 *
 * P5 builds:
 * - "Verify <name> · Compare in person or on a call you trust. Every group must match."
 * - Their code: FingerprintText(Verify, monoVerify 20sp) [Show full 64]; Your code (Surface).
 *   Groups are read one by one ("group 1 of 8").
 * - [Codes match: trust] -> `setPeerVisibility(TRUSTED)` (clears keyChanged), snackbar
 *   "<name> is trusted", then [onVerified]. [Codes don't match] -> dialog "Don't trust this
 *   device..." [Block] [Cancel].
 * - "Check device ID with QR" (Text) -> [onScanQr]. When [scannedDeviceId] arrives, show
 *   "Device ID matches. This doesn't check their code." (neutral, no check glyph) or
 *   "Different device", then call [onScannedDeviceIdConsumed]. A QR only proves the device ID.
 * - No key -> NoKey state with both buttons disabled.
 *
 * @param scannedDeviceId device ID returned by a Verify scan for this peer, or null.
 * @param onScannedDeviceIdConsumed tell the shell the scan result was read.
 * @param onVerified pops back after a successful match.
 */
@Composable
fun VerifyPeerRoute(
    peerId: String,
    scannedDeviceId: String?,
    onScannedDeviceIdConsumed: () -> Unit,
    onBack: () -> Unit,
    onVerified: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_verify_peer), onBack = onBack, modifier = modifier)
}
