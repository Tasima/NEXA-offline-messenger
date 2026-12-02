// YouRoute - Entry point of the You tab (own identity, fingerprint, QR code).
package com.asylo.nexa.feature.identity

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * You tab root (blueprint 5.10; `YouScreen.kt`). Back returns to Chats (shell rule).
 *
 * P5 builds:
 * - Top bar "You" with [settings] -> [onOpenSettings].
 * - Identity card: photo (Standard) or identicon, name, @username, Standard / Ghost chip;
 *   "Device fingerprint" FingerprintText(Full, Grid) with copy; "Shared by every account on this
 *   phone". Key missing -> [Set up keys] (`initializeDeviceKeys`).
 * - QR card (240dp, dark modules on #E8E8EC): "Scan to connect. Contains only your device ID. It
 *   doesn't verify you; compare codes for that." [Scan a code] -> [onOpenScanner]; [Share]
 *   (hidden in Ghost; FileProvider `cacheDir/images/nexa_qr_code.png`, no storage permission).
 * - Rows: Edit profile (Standard only) -> [onOpenProfileEdit]; Connectivity & power ->
 *   [onOpenControlPanel]; Safety -> [onOpenSafety]; Groups -> [onOpenGroups]; About -> [onOpenAbout].
 * - QR generation stays in `QRCodeGenerator`; bitmaps decoded off main, never recycled while shown.
 */
@Composable
fun YouRoute(
    onOpenSettings: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenControlPanel: () -> Unit,
    onOpenSafety: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_you), onBack = null, modifier = modifier)
}
