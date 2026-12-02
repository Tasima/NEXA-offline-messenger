// WelcomeRoute - Entry point of the Welcome screen (signed-out graph root).
package com.asylo.nexa.feature.onboarding.welcome

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Welcome: choose Standard or Ghost (blueprint 5.1). Back exits the app (no Up affordance).
 *
 * The screen holds no state, so it has no ViewModel. The "previous Ghost identity is no longer
 * available" notice is shown by GhostSetup, which is where an orphaned vault is detected (resume).
 *
 * @param onStandard opens StandardAuth in Create mode.
 * @param onGhost opens GhostSetup.
 * @param onSignIn opens StandardAuth in SignIn mode.
 * @param onAbout opens About.
 */
@Composable
fun WelcomeRoute(
    onStandard: () -> Unit,
    onGhost: () -> Unit,
    onSignIn: () -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WelcomeScreen(
        onStandard = onStandard,
        onGhost = onGhost,
        onSignIn = onSignIn,
        onAbout = onAbout,
        modifier = modifier,
    )
}
