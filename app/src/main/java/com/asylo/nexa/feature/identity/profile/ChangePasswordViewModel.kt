// ChangePasswordViewModel - Validates and changes the Standard account's password (never trimmed).
package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Change password (blueprint 5.18). Errors map to fields: a wrong current password to the current
 * field, a short new password to the new field, a mismatch to the confirm field. The text is
 * passed to `changeCurrentUserPassword` exactly as typed and cleared after success.
 */
class ChangePasswordViewModel(
    session: SessionRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    val currentPassword = TextFieldState()
    val newPassword = TextFieldState()
    val confirmPassword = TextFieldState()

    private val _state = MutableStateFlow(
        ChangePasswordUiState(
            isGhost = (session.session.value as? SessionState.SignedIn)?.account?.type == AccountType.GHOST,
        ),
    )
    val state: StateFlow<ChangePasswordUiState> = _state.asStateFlow()

    private val eventChannel = Channel<ChangePasswordEvent>(Channel.BUFFERED)
    val events: Flow<ChangePasswordEvent> = eventChannel.receiveAsFlow()

    init {
        clearOnEdit(currentPassword) { it.copy(currentError = null) }
        clearOnEdit(newPassword) { it.copy(newError = null) }
        clearOnEdit(confirmPassword) { it.copy(confirmError = null) }
    }

    fun onAction(action: ChangePasswordAction) {
        when (action) {
            ChangePasswordAction.Submit -> submit()
        }
    }

    private fun submit() {
        val snapshot = _state.value
        if (!snapshot.editable || snapshot.isGhost) return
        val currentText = currentPassword.text.toString()
        val newText = newPassword.text.toString()
        val confirmText = confirmPassword.text.toString()
        val currentError = if (currentText.isEmpty()) UiText.Res(R.string.identity_password_current_required) else null
        val newError = if (newText.length < UsernamePolicy.MIN_PASSWORD_LENGTH) {
            UiText.Res(R.string.identity_password_too_short, UsernamePolicy.MIN_PASSWORD_LENGTH)
        } else {
            null
        }
        val confirmError = if (confirmText != newText) UiText.Res(R.string.identity_password_mismatch) else null
        if (currentError != null || newError != null || confirmError != null) {
            _state.update { it.copy(currentError = currentError, newError = newError, confirmError = confirmError) }
            return
        }
        _state.update { it.copy(saving = true, currentError = null, newError = null, confirmError = null) }
        viewModelScope.launch {
            val result = try {
                accounts.changeCurrentUserPassword(currentText, newText)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                PasswordChangeResult.Failure
            }
            onResult(result)
        }
    }

    private fun onResult(result: PasswordChangeResult) {
        when (result) {
            PasswordChangeResult.Success -> {
                currentPassword.clearText()
                newPassword.clearText()
                confirmPassword.clearText()
                _state.update { it.copy(saving = false, done = true) }
                send(ChangePasswordEvent.Changed)
            }
            PasswordChangeResult.IncorrectPassword -> _state.update {
                it.copy(saving = false, currentError = UiText.Res(R.string.identity_password_incorrect))
            }
            PasswordChangeResult.TooShort -> _state.update {
                it.copy(
                    saving = false,
                    newError = UiText.Res(R.string.identity_password_too_short, UsernamePolicy.MIN_PASSWORD_LENGTH),
                )
            }
            PasswordChangeResult.NotLoggedIn -> {
                _state.update { it.copy(saving = false) }
                send(ChangePasswordEvent.ShowMessage(UiText.Res(R.string.identity_password_signed_out)))
            }
            PasswordChangeResult.Failure -> {
                _state.update { it.copy(saving = false) }
                send(ChangePasswordEvent.ShowMessage(UiText.Res(R.string.identity_password_failed)))
            }
        }
    }

    private fun clearOnEdit(field: TextFieldState, clear: (ChangePasswordUiState) -> ChangePasswordUiState) {
        viewModelScope.launch {
            snapshotFlow { field.text.toString() }
                .distinctUntilChanged()
                .drop(1)
                .collect { _state.update(clear) }
        }
    }

    private fun send(event: ChangePasswordEvent) {
        eventChannel.trySend(event)
    }
}
