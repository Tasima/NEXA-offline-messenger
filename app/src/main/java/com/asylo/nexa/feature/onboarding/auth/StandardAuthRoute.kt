// StandardAuthRoute - Entry point of Standard sign-in / account creation.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Standard sign in / create account, NeonBlue accent (blueprint 5.2;
 * `StandardOnboardingScreen.kt`). A successful sign-in or registration changes the session, and
 * the shell swaps to the signed-in graph by itself: there is no "signed in" callback.
 *
 * P5 builds:
 * - "Welcome to NEXA · Accounts are stored only in NEXA on this phone. No server."
 * - Sign in | Create account toggle (connected ToggleButtons, Role.RadioButton); the mode is
 *   ViewModel state seeded from [startInCreateMode], not a route.
 * - Username with live availability (`SessionRepository.checkUsername`, 350ms debounce,
 *   Idle/Checking/Available/Taken/Reserved/Invalid/CheckFailed); password (+ confirm in create,
 *   min 6, must match); passwords are never trimmed, usernames are; `(?i)^ghost-` is reserved.
 * - "Stay signed in" (written only after successful auth); IME Done submits.
 * - Errors inline: UserNotFound, InvalidCredentials, Taken ("Already used on this phone" +
 *   [Sign in instead]); key-init failure -> land, then snackbar.
 * - Forgot sheet: "Passwords can't be recovered: there's no server." [Create a new account]
 *   [Go Ghost] [Close]. No blanket permission request, no toasts.
 *
 * @param startInCreateMode true for Create account, false for Sign in.
 * @param onBack returns to Welcome.
 * @param onGoGhost opens GhostSetup ("Go Ghost: no name, no password").
 */
@Composable
fun StandardAuthRoute(
    startInCreateMode: Boolean,
    onBack: () -> Unit,
    onGoGhost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_standard_auth), onBack = onBack, modifier = modifier)
}
