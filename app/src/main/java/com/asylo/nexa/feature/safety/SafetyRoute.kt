// SafetyRoute - Entry point of Safety (message security, screen security, panic sign-out).
package com.asylo.nexa.feature.safety

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Safety (blueprint 5.16; `SafetyScreen.kt`). Ships only in P5.7, after Verify and FAILED
 * surfacing exist.
 *
 * P5 builds:
 * - MESSAGE SECURITY radio rows in a selectableGroup (Open / Trusted only, with trusted count) and
 *   the three guard dialogs; "Verify someone" -> [onVerifySomeone].
 *   `settingsRepository.setMessagingSecurityMode` (the shell applies it to DTN).
 * - SCREEN: Block screenshots (Standard default off; Ghost on and locked) ->
 *   `uiPreferences.setScreenSecurity` (the shell's ScreenSecurityEffect applies FLAG_SECURE).
 * - EMERGENCY: Panic sign-out card with HoldToConfirmButton -> `SessionRepository.signOut(PANIC)`;
 *   "Doesn't erase messages; a full wipe isn't available yet."
 * - COMING SOON rows with the Soon badge: Full wipe; App lock and duress PIN; Disappearing messages.
 */
@Composable
fun SafetyRoute(
    onBack: () -> Unit,
    onVerifySomeone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_safety), onBack = onBack, modifier = modifier)
}
