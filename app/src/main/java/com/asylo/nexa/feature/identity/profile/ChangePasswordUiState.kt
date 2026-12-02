// ChangePasswordUiState - State, actions and events of Change password.
package com.asylo.nexa.feature.identity.profile

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.ui.UiText

/**
 * The three password fields are ViewModel-owned `TextFieldState`s (never saved, never trimmed);
 * each error shows under its own field and clears when that field is edited.
 */
@Immutable
data class ChangePasswordUiState(
    val isGhost: Boolean = false,
    val currentError: UiText? = null,
    val newError: UiText? = null,
    val confirmError: UiText? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val editable: Boolean get() = !saving && !done
}

sealed interface ChangePasswordAction {
    data object Submit : ChangePasswordAction
}

/** The change's success is state ([ChangePasswordUiState.done]), so a rotation can't lose it. */
sealed interface ChangePasswordEvent {
    data class ShowMessage(val message: UiText) : ChangePasswordEvent
}
