// PermissionsPrimerRoute - Entry point of the nearby-messaging permissions primer.
package com.asylo.nexa.feature.onboarding.permissions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Permissions primer (blueprint 5.4). The shell opens it automatically after sign-in when Nearby
 * permissions are missing and the primer was never completed (first run), and on demand ("fix").
 *
 * P5 builds:
 * - "Set up nearby messaging · NEXA talks to phones around you directly."
 * - Card "Find people nearby" [Needed] (Bluetooth & Wi-Fi; "Android may call it Location. NEXA
 *   never reads your location."): Allow | Allowed | Try again | Open settings, via
 *   `core/permissions` PermissionGate with `PermissionGroup.Nearby`.
 * - Card "Background notice" [Optional, API 33+] via `PermissionGroup.Notifications`.
 * - Info rows: camera is asked when you scan; Bluetooth off [Turn on]; Location off (API <= 30).
 * - [Continue] writes `uiPreferences.setPermissionsPrimerDone(true)` then [onDone]; "Continue
 *   without nearby" (Text) only while Nearby is not granted. Re-check in LifecycleResumeEffect.
 * - Once granted: `MeshController.ensureStarted()` (the shell's MeshAutoStart also does this).
 * - Never requests storage, media or RECORD_AUDIO.
 *
 * @param firstRun true when shown automatically after the first sign-in.
 * @param onDone Continue: returns to Conversations (first run) or to the caller (fix).
 * @param onBack same destination as [onDone], without marking the primer done.
 */
@Composable
fun PermissionsPrimerRoute(
    firstRun: Boolean,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_permissions_primer), onBack = onBack, modifier = modifier)
}
