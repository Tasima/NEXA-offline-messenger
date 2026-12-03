// StandardAuthRoute - Entry point of Standard sign-in / account creation.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Standard sign in / create account, NeonBlue accent (blueprint 5.2;
 * [StandardOnboardingScreen]). A successful sign-in or registration changes the session, and the
 * shell swaps to the signed-in graph by itself: there is no "signed in" callback.
 *
 * The mode is ViewModel state seeded from [startInCreateMode], not a route. The ViewModel lives in
 * the onboarding store, which the shell clears at sign-in, so typed credentials never outlive the
 * flow; passwords are never saved or trimmed.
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
    val features = LocalFeatureDependencies.current
    val viewModel: StandardAuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { StandardAuthViewModel(features.sessionRepository, startInCreateMode) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            StandardAuthEvent.NavigateGhost -> onGoGhost()
            is StandardAuthEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }
    StandardOnboardingScreen(
        state = state,
        username = viewModel.username,
        password = viewModel.password,
        confirmPassword = viewModel.confirmPassword,
        onAction = viewModel::onAction,
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
