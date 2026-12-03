// GhostSetupRoute - Entry point of Ghost identity creation / resume.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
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
import com.asylo.nexa.core.ui.SecureScreenEffect
import com.asylo.nexa.di.LocalFeatureDependencies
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
 *   The request is reference-counted ([SecureScreenEffect]): the shell keeps its own one for the
 *   Ghost session, so leaving this screen (Enter NEXA) never clears the flag.
 * - Rendered by the shell's single onboarding call site, so the graph survives the sign-in that
 *   `continueAsGhost` causes and the Ready step shows.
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
    val features = LocalFeatureDependencies.current
    val viewModel: GhostSetupViewModel = viewModel(
        factory = viewModelFactory {
            initializer { GhostSetupViewModel(features.sessionRepository, features.identityRepository) }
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
    SecureScreenEffect(enabled = true)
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

