// GhostSetupRoute - Entry point of Ghost identity creation / resume.
package com.asylo.nexa.feature.onboarding.ghost

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.AppModule
import kotlinx.coroutines.launch

/**
 * Ghost setup (blueprint 5.3; [GhostOnboardingScreen], always in `NexaTheme(Ghost)`). The shell
 * switches to the signed-in graph when the session becomes SignedIn, unless this screen holds it.
 *
 * - [onCreateStarted] runs before every `continueAsGhost(...)` (create, start new, resume, try
 *   again) so the Ready step can render after the session flips to SignedIn.
 * - [onEnter] runs on [Enter NEXA], and also when a flight ends without a Ghost session (failure,
 *   orphaned vault) so the hold is released.
 * - System Back is ignored while Creating; on Ready it enters NEXA (the user is already signed in).
 * - The whole screen is FLAG_SECURE (no screenshots, no Recents thumbnail), as the Intro promises.
 *
 * TODO(P5-merge): shell/NexaRoot.kt calls `OnboardingGraph` from two `when` branches (SignedOut,
 *  and SignedIn while `holdOnboarding`). When `continueAsGhost` signs in, the SignedOut subtree is
 *  disposed and a new graph starts at Welcome (`rememberNexaBackStack` is keyed by composition
 *  position), so this screen's Ready step never shows. Render onboarding from ONE call site:
 *  ```
 *  val signedIn = current as? SessionState.SignedIn
 *  if (current is SessionState.SignedOut || (signedIn != null && holdOnboarding)) {
 *      ScreenSecurityEffect(enabled = signedIn?.account?.type == AccountType.GHOST)
 *      NexaTheme(NexaIdentityMode.Standard, reducedMotion) { OnboardingGraph(authGate, modifier) }
 *  } else when (current) { Loading -> black box; SignedIn -> the existing main-graph branch }
 *  ```
 *  The `ScreenSecurityEffect` line keeps FLAG_SECURE on for the held Ghost session on top of this
 *  screen's own effect. Add a NexaRoot regression test (SignedOut -> GhostSetup -> SignedIn with
 *  the hold set must still show "You're a Ghost") once the shell can render routes over fakes.
 *
 * @param onBack returns to Welcome.
 * @param onUseStandard opens StandardAuth in Create mode.
 * @param onCreateStarted keeps this screen on top after the session becomes SignedIn.
 * @param onEnter hands over to the signed-in graph (releases the hold).
 */
@Composable
fun GhostSetupRoute(
    onBack: () -> Unit,
    onUseStandard: () -> Unit,
    onCreateStarted: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: GhostSetupViewModel = viewModel(
        factory = viewModelFactory {
            initializer { GhostSetupViewModel(AppModule.sessionRepository, AppModule.identityRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentOnEnter by rememberUpdatedState(onEnter)
    val currentOnCreateStarted by rememberUpdatedState(onCreateStarted)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            GhostSetupEvent.ReleaseHold -> currentOnEnter()
            is GhostSetupEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }
    GhostScreenSecurityEffect()
    NexaTheme(NexaIdentityMode.Ghost, reducedMotion = NexaTheme.motion.reduced) {
        GhostOnboardingScreen(
            state = state,
            onAction = { action -> viewModel.onAction(action, onCreateStarted = { currentOnCreateStarted() }) },
            onUseStandard = onUseStandard,
            onEnter = onEnter,
            onBack = onBack,
            modifier = modifier,
            snackbarHostState = snackbarHostState,
        )
    }
}

/**
 * FLAG_SECURE plus no Recents screenshot while Ghost setup is on screen (mirrors the shell's
 * `ScreenSecurityEffect`, which features must not depend on). Cleared when the screen leaves; the
 * signed-in graph applies its own effect for Ghost sessions afterwards (Compose runs disposals
 * before new effects, so the flag stays set across the hand-over).
 */
@Composable
private fun GhostScreenSecurityEffect() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.setScreenSecure(true)
        onDispose { activity.setScreenSecure(false) }
    }
}

private fun Activity.setScreenSecure(secure: Boolean) {
    if (secure) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!secure)
}
