// StandardAuthUiState - State, actions and events of Standard sign in / account creation.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.ui.UiText

/** Screen-local mode (the route argument is only the starting value). */
enum class StandardAuthMode { SignIn, Create }

/** Live availability of the typed username (checked in Create mode only). */
enum class UsernameStatus { Idle, Checking, Available, Taken, Reserved, Invalid, CheckFailed }

/** A recovery shortcut shown under a username error. */
enum class UsernameErrorAction { SignInInstead, CreateInstead }

/**
 * @property usernameError inline error under the username field (set on submit or by the server
 *   answer); live availability is in [usernameStatus].
 * @property usernameErrorAction recovery button shown with the username message, if any.
 * @property canSubmit every required field is filled and nothing is in flight; the remaining rules
 *   are checked on submit so the user sees why instead of a dead button.
 */
@Immutable
data class StandardAuthUiState(
    val mode: StandardAuthMode,
    val usernameStatus: UsernameStatus = UsernameStatus.Idle,
    val usernameError: UiText? = null,
    val usernameErrorAction: UsernameErrorAction? = null,
    val passwordError: UiText? = null,
    val confirmError: UiText? = null,
    val rememberMe: Boolean = false,
    val isSubmitting: Boolean = false,
    val canSubmit: Boolean = false,
    val showForgotSheet: Boolean = false,
) {
    val isCreate: Boolean get() = mode == StandardAuthMode.Create
}

sealed interface StandardAuthAction {
    data class ModeChange(val mode: StandardAuthMode) : StandardAuthAction
    data class RememberMe(val checked: Boolean) : StandardAuthAction
    data object Submit : StandardAuthAction
    data object Forgot : StandardAuthAction
    data object DismissSheet : StandardAuthAction
    data object GoGhost : StandardAuthAction
}

sealed interface StandardAuthEvent {
    data object NavigateGhost : StandardAuthEvent
    data class ShowMessage(val message: UiText) : StandardAuthEvent
}
