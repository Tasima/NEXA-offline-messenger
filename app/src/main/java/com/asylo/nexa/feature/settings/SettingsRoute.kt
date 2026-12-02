// SettingsRoute - Entry point of Settings.
package com.asylo.nexa.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Settings (blueprint 5.15; `SettingsScreen.kt`). Logging out changes the session; the shell
 * switches to the signed-out graph by itself.
 *
 * P5 builds:
 * - ACCOUNT: account row -> [onOpenProfileEdit] (Ghost: "Ghost identity · fingerprint", no
 *   chevron); "Stay signed in" (Ghost: on, locked); Log out / "Sign out of Ghost" with the
 *   confirm copy from 5.15 -> `SessionRepository.signOut()`.
 * - SECURITY: "Message security: Open (not encrypted)" -> [onOpenSafety].
 * - PERMISSIONS: Nearby / Camera / Notifications rows with text status via `core/permissions`.
 * - NOTIFICATIONS: "Message alerts: Not available yet"; "Notification settings" (system intent).
 * - ACCESSIBILITY: Reduce motion (System / On / Off) -> `uiPreferences.setReduceMotion`.
 * - MESH & STORAGE: "Relay window: 1 hour (fixed)"; "History: last 500 messages kept per account".
 * - ABOUT: version from PackageManager; About -> [onOpenAbout]; backup note.
 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenSafety: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_settings), onBack = onBack, modifier = modifier)
}
