// ChangePasswordRoute - Entry point of Change password (Standard accounts only).
package com.asylo.nexa.feature.identity.profile

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Change password (blueprint 5.18; [ChangePasswordScreen]).
 *
 * - Three NexaSecureTextFields (current, new, confirm), never trimmed, never saved.
 * - Errors: IncorrectPassword -> current field; TooShort -> new field; mismatch -> confirm.
 * - Copy: "Passwords can't be recovered; there is no server."
 * - Data: `changeCurrentUserPassword`; on success a "Password changed" snackbar, then [onDone]
 *   (the shell pops back to ProfileEdit). Ghost accounts see [GhostNotApplicableScreen].
 */
@Composable
fun ChangePasswordRoute(
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val context = LocalContext.current
    val viewModel: ChangePasswordViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ChangePasswordViewModel(features.sessionRepository, features.accountRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val changedMessage = stringResource(R.string.identity_password_changed)
    // Leave exactly once: the post-success dwell and a back press must not both pop.
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    var finished by remember { mutableStateOf(false) }
    val finish = { leave: () -> Unit ->
        if (!finished) {
            finished = true
            leave()
        }
    }
    // While the change runs, every back (system or top bar) waits for the result, so the user
    // always learns whether the password changed; afterwards back leaves like the dwell would.
    val back = {
        when {
            state.saving -> Unit
            state.done -> finish(currentOnDone)
            else -> finish(currentOnBack)
        }
    }
    BackHandler(enabled = state.saving || state.done) { back() }

    // Driven by state, not a one-shot event: a rotation during the dwell restarts it.
    LaunchedEffect(state.done) {
        if (state.done) {
            launch { snackbarHostState.showSnackbar(changedMessage) }
            delay(SAVED_DWELL_MS)
            finish(currentOnDone)
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ChangePasswordEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    ChangePasswordScreen(
        state = state,
        fields = remember(viewModel) {
            ChangePasswordFields(viewModel.currentPassword, viewModel.newPassword, viewModel.confirmPassword)
        },
        onAction = viewModel::onAction,
        onBack = back,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
