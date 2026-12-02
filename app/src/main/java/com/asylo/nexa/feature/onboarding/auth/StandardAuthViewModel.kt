// StandardAuthViewModel - Standard sign in / account creation: validation, live name check, submit.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the three text fields (passwords are never saved and never trimmed; usernames are trimmed)
 * and the form state. In Create mode the typed name is checked after [usernameDebounceMs]
 * (`SessionRepository.checkUsername`); every new keystroke cancels the pending check.
 *
 * A successful sign-in or registration switches the session; the shell then replaces the whole
 * signed-out graph, so there is no success event. Remember-me is passed to the session, which
 * writes it only after the account was verified.
 *
 * TODO(P5-merge): blueprint 5.2 wants "Encryption keys couldn't be set up; encrypted chats are
 *  unavailable" as a snackbar after landing when key initialisation fails. SessionController
 *  swallows that failure (`completeSignIn` only logs it), so nothing can show it yet. Needed:
 *  expose it on the session (e.g. `LocalAccount.keysReady` or a `SessionRepository.events` flow)
 *  and show the snackbar from the signed-in graph, since this screen is gone by then. (GhostSetup's
 *  Ready step already shows the same sentence when the device key is missing.)
 */
class StandardAuthViewModel(
    private val sessionRepository: SessionRepository,
    startInCreateMode: Boolean,
    private val usernameDebounceMs: Long = USERNAME_DEBOUNCE_MS,
) : ViewModel() {

    val username = TextFieldState()
    val password = TextFieldState()
    val confirmPassword = TextFieldState()

    private val form = MutableStateFlow(
        StandardAuthUiState(mode = if (startInCreateMode) StandardAuthMode.Create else StandardAuthMode.SignIn),
    )

    private val fields: Flow<Fields> = snapshotFlow {
        Fields(username.text.toString(), password.text.toString(), confirmPassword.text.toString())
    }

    val state: StateFlow<StandardAuthUiState> = combine(form, fields) { current, typed ->
        current.copy(canSubmit = canSubmit(current, typed))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), form.value)

    private val eventChannel = Channel<StandardAuthEvent>(Channel.BUFFERED)
    val events: Flow<StandardAuthEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(snapshotFlow { username.text.toString().trim() }, form.map { it.mode }) { name, mode -> name to mode }
                .distinctUntilChanged()
                .collectLatest { (name, mode) -> checkUsername(name, mode) }
        }
        // Editing a field clears the error shown under it.
        clearOnEdit(username) { it.copy(usernameError = null, usernameErrorAction = null) }
        clearOnEdit(password) { it.copy(passwordError = null) }
        clearOnEdit(confirmPassword) { it.copy(confirmError = null) }
    }

    fun onAction(action: StandardAuthAction) {
        when (action) {
            is StandardAuthAction.ModeChange -> form.update {
                it.copy(
                    mode = action.mode,
                    usernameError = null,
                    usernameErrorAction = null,
                    passwordError = null,
                    confirmError = null,
                    showForgotSheet = false,
                )
            }
            is StandardAuthAction.RememberMe -> form.update { it.copy(rememberMe = action.checked) }
            StandardAuthAction.Submit -> submit()
            StandardAuthAction.Forgot -> form.update { it.copy(showForgotSheet = true) }
            StandardAuthAction.DismissSheet -> form.update { it.copy(showForgotSheet = false) }
            StandardAuthAction.GoGhost -> {
                form.update { it.copy(showForgotSheet = false) }
                eventChannel.trySend(StandardAuthEvent.NavigateGhost)
            }
        }
    }

    // --- Username availability ---

    /** Runs under collectLatest: a new keystroke or mode change cancels the pending lookup. */
    private suspend fun checkUsername(name: String, mode: StandardAuthMode) {
        if (mode != StandardAuthMode.Create || name.isEmpty()) {
            setStatus(UsernameStatus.Idle)
            return
        }
        // Local rules answer at once; only the availability lookup waits for typing to settle.
        UsernamePolicy.validate(name)?.let {
            setStatus(it.toStatus())
            return
        }
        setStatus(UsernameStatus.Checking)
        delay(usernameDebounceMs)
        val result = try {
            sessionRepository.checkUsername(name)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            UsernameCheck.CheckFailed
        }
        setStatus(result.toStatus())
    }

    private fun setStatus(status: UsernameStatus) = form.update { it.copy(usernameStatus = status) }

    // --- Submit ---

    private fun submit() {
        val current = form.value
        if (current.isSubmitting) return
        val name = username.text.toString().trim()
        val secret = password.text.toString() // never trimmed
        val confirm = confirmPassword.text.toString()
        val invalid = validate(current, name, secret, confirm)
        if (invalid != null) {
            form.value = invalid
            return
        }
        form.update { it.copy(isSubmitting = true, showForgotSheet = false) }
        viewModelScope.launch {
            try {
                when (current.mode) {
                    StandardAuthMode.SignIn -> onSignIn(sessionRepository.signIn(name, secret, current.rememberMe))
                    StandardAuthMode.Create ->
                        onRegistered(sessionRepository.registerStandard(name, secret, current.rememberMe))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val message = if (current.mode == StandardAuthMode.Create) {
                    R.string.onboarding_auth_create_failed
                } else {
                    R.string.onboarding_auth_sign_in_failed
                }
                eventChannel.trySend(StandardAuthEvent.ShowMessage(UiText.Res(message)))
            } finally {
                form.update { it.copy(isSubmitting = false) }
            }
        }
    }

    /** Returns the state with field errors set, or null when the form may be submitted. */
    private fun validate(current: StandardAuthUiState, name: String, secret: String, confirm: String): StandardAuthUiState? {
        val create = current.mode == StandardAuthMode.Create
        var usernameError: UiText? = null
        var usernameAction: UsernameErrorAction? = null
        when (UsernamePolicy.validate(name)) {
            UsernameCheck.Blank -> usernameError = UiText.Res(R.string.onboarding_auth_username_blank)
            UsernameCheck.Reserved -> usernameError = UiText.Res(R.string.onboarding_auth_username_reserved)
            UsernameCheck.TooLong -> usernameError = if (create) {
                UiText.Plural(R.plurals.onboarding_auth_username_too_long, UsernamePolicy.MAX_LENGTH, UsernamePolicy.MAX_LENGTH)
            } else {
                null // no such account can exist; the session answers "not found"
            }
            else -> if (create && current.usernameStatus == UsernameStatus.Taken) {
                usernameError = UiText.Res(R.string.onboarding_auth_username_taken)
                usernameAction = UsernameErrorAction.SignInInstead
            }
        }
        val passwordError = when {
            secret.isEmpty() && !create -> UiText.Res(R.string.onboarding_auth_password_blank)
            create && secret.length < UsernamePolicy.MIN_PASSWORD_LENGTH ->
                UiText.Plural(
                    R.plurals.onboarding_auth_password_too_short,
                    UsernamePolicy.MIN_PASSWORD_LENGTH,
                    UsernamePolicy.MIN_PASSWORD_LENGTH,
                )
            else -> null
        }
        val confirmError = if (create && confirm != secret) UiText.Res(R.string.onboarding_auth_confirm_mismatch) else null
        if (usernameError == null && passwordError == null && confirmError == null) return null
        return current.copy(
            usernameError = usernameError,
            usernameErrorAction = usernameAction,
            passwordError = passwordError,
            confirmError = confirmError,
        )
    }

    private fun onSignIn(result: AuthenticationResult) {
        when (result) {
            is AuthenticationResult.Success -> Unit // the shell swaps to the signed-in graph
            AuthenticationResult.UserNotFound -> form.update {
                it.copy(
                    usernameError = UiText.Res(R.string.onboarding_auth_username_not_found),
                    usernameErrorAction = UsernameErrorAction.CreateInstead,
                )
            }
            AuthenticationResult.InvalidCredentials -> form.update {
                it.copy(passwordError = UiText.Res(R.string.onboarding_auth_password_wrong))
            }
        }
    }

    private fun onRegistered(result: RegistrationResult) {
        when (result) {
            is RegistrationResult.Success -> Unit // the shell swaps to the signed-in graph
            RegistrationResult.UsernameTaken -> form.update {
                it.copy(
                    usernameStatus = UsernameStatus.Taken,
                    usernameError = UiText.Res(R.string.onboarding_auth_username_taken),
                    usernameErrorAction = UsernameErrorAction.SignInInstead,
                )
            }
            RegistrationResult.InvalidInput ->
                eventChannel.trySend(StandardAuthEvent.ShowMessage(UiText.Res(R.string.onboarding_auth_invalid_input)))
            RegistrationResult.Failure ->
                eventChannel.trySend(StandardAuthEvent.ShowMessage(UiText.Res(R.string.onboarding_auth_create_failed)))
        }
    }

    private fun clearOnEdit(field: TextFieldState, clear: (StandardAuthUiState) -> StandardAuthUiState) {
        viewModelScope.launch {
            snapshotFlow { field.text.toString() }
                .distinctUntilChanged()
                .drop(1)
                .collect { form.update(clear) }
        }
    }

    override fun onCleared() {
        // Do not keep typed secrets in memory longer than the screen.
        password.clearText()
        confirmPassword.clearText()
    }

    private data class Fields(val username: String, val password: String, val confirm: String)

    private fun canSubmit(current: StandardAuthUiState, typed: Fields): Boolean =
        !current.isSubmitting &&
            typed.username.isNotBlank() &&
            typed.password.isNotEmpty() &&
            (current.mode == StandardAuthMode.SignIn || typed.confirm.isNotEmpty())

    companion object {
        const val USERNAME_DEBOUNCE_MS = 350L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal fun UsernameCheck.toStatus(): UsernameStatus = when (this) {
    UsernameCheck.Blank -> UsernameStatus.Idle
    UsernameCheck.TooLong -> UsernameStatus.Invalid
    UsernameCheck.Reserved -> UsernameStatus.Reserved
    UsernameCheck.Taken -> UsernameStatus.Taken
    UsernameCheck.Available -> UsernameStatus.Available
    UsernameCheck.CheckFailed -> UsernameStatus.CheckFailed
}
