// GhostSetupRoute - Entry point of Ghost identity creation / resume.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Ghost setup (blueprint 5.3; `GhostOnboardingScreen.kt`, wrap the screen in
 * `NexaTheme(NexaIdentityMode.Ghost)`). The shell switches to the signed-in graph when the session
 * becomes SignedIn.
 *
 * P5 builds:
 * - Intro: what Ghost does (no name/photo/password, screenshots blocked, share-as-image off) and
 *   the neutral "What Ghost can't hide" list; [x] I understand; [Create Ghost identity] (Violet);
 *   "Use a Standard account" -> [onUseStandard]. With a vault: [Resume Ghost · short fp] and
 *   [Start a new Ghost] (confirm dialog).
 * - Creating: CircularWavyProgressIndicator (static when reduced), min 600ms; Back is ignored.
 * - Ready: fingerprint (Short), legacy handle note, [Enter NEXA].
 * - Error: SecureStorageUnavailable / RegistrationFailed with [Use Standard] [Try again].
 * - UiState Intro|Creating|Ready|Error; single-flight create behind a Mutex;
 *   `SessionRepository.ghostStatus()` / `continueAsGhost(newIdentity)`. Wipe is not offered.
 *
 * @param onBack returns to Welcome (the screen must ignore it while Creating).
 * @param onUseStandard opens StandardAuth in Create mode.
 * @param onCreateStarted must be called BEFORE `continueAsGhost(...)`: it keeps this screen on
 *   top after the session becomes SignedIn, so the Ready step can render.
 * @param onEnter "Enter NEXA" on the Ready step: hands over to the signed-in graph. Also call it
 *   if creation fails after [onCreateStarted] (so the hold is released).
 */
@Composable
fun GhostSetupRoute(
    onBack: () -> Unit,
    onUseStandard: () -> Unit,
    onCreateStarted: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_ghost_setup), onBack = onBack, modifier = modifier)
}
