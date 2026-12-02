// SettingsViewModel - Account, remember-me, security summary, reduce motion and logout.
package com.asylo.nexa.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Blueprint 5.15. Logging out calls [SessionRepository.signOut] (NORMAL); the shell swaps to the
 * signed-out graph when the session changes. Permissions and the app version are read by the
 * route (they need an Activity / PackageManager), not here.
 */
class SettingsViewModel(
    private val session: SessionRepository,
    private val settings: SettingsRepository,
    identity: IdentityRepository,
    private val uiPreferences: UiPreferencesRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private data class Local(
        val showLogoutConfirm: Boolean = false,
        val isLoggingOut: Boolean = false,
        /** Bumped after each remember-me write so the switch re-reads the preferences. */
        val rememberMeVersion: Int = 0,
    )

    private val local = MutableStateFlow(Local())

    private val account: Flow<LocalAccount?> =
        session.session.map { (it as? SessionState.SignedIn)?.account }.distinctUntilChanged()

    /** Loading until the IO read returns, so "not set up" is never shown just because it's early. */
    private val deviceKey: Flow<GhostKeyUi> = flow {
        emit(GhostKeyUi.Loading)
        val key = withContext(ioDispatcher) { runCatching { identity.getDevicePublicKey() }.getOrNull() }
        emit(KeyFingerprint.ofOrNull(key)?.let { GhostKeyUi.Ready(FingerprintUi(it.hex)) } ?: GhostKeyUi.Missing)
    }

    val state: StateFlow<SettingsUiState> = combine(
        account,
        deviceKey,
        settings.messagingSecurityModeFlow,
        uiPreferences.reduceMotion,
        local,
    ) { account, deviceKey, mode, reduceMotion, local ->
        val ghost = account?.type == AccountType.GHOST
        SettingsUiState(
            account = account?.let {
                SettingsAccountUi(
                    isGhost = ghost,
                    displayName = it.displayName,
                    username = it.username,
                    ghostKey = if (ghost) deviceKey else null,
                )
            },
            rememberMe = ghost || (account != null && isRemembered(account.userId)),
            rememberMeLocked = ghost,
            securityMode = mode,
            reduceMotion = reduceMotion,
            showLogoutConfirm = local.showLogoutConfirm,
            isLoggingOut = local.isLoggingOut,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetRememberMe -> setRememberMe(action.enabled)
            is SettingsAction.SetReduceMotion -> uiPreferences.setReduceMotion(action.value)
            SettingsAction.LogoutClicked -> if (!local.value.isLoggingOut) {
                local.update { it.copy(showLogoutConfirm = true) }
            }
            SettingsAction.DismissLogout -> local.update { it.copy(showLogoutConfirm = false) }
            SettingsAction.ConfirmLogout -> logout()
        }
    }

    private fun isRemembered(userId: String): Boolean =
        settings.isRememberMeEnabled() && settings.getRememberedUserId() == userId

    private fun setRememberMe(enabled: Boolean) {
        val account = (session.session.value as? SessionState.SignedIn)?.account ?: return
        if (account.type == AccountType.GHOST) return
        settings.setRememberMeEnabled(enabled)
        if (enabled) settings.rememberUser(account.userId) else settings.clearRememberedUser()
        local.update { it.copy(rememberMeVersion = it.rememberMeVersion + 1) }
    }

    // TODO(P5-merge): blueprint 5.15 also wants the snackbar "Message security is Open (not
    //  encrypted)" after the next sign-in when logout reset Trusted-only. Needs a persisted flag
    //  (e.g. UiPreferencesRepository.securityResetNoticePending, set by SessionController.signOut
    //  when the mode was REQUIRE_TRUSTED) that the shell shows and clears after SignedIn.
    private fun logout() {
        if (local.value.isLoggingOut) return
        local.update { it.copy(showLogoutConfirm = false, isLoggingOut = true) }
        viewModelScope.launch {
            // The session store (and this ViewModel) is cleared once signed out; finish regardless.
            val signedOut = withContext(NonCancellable) { runCatching { session.signOut(SignOutMode.NORMAL) }.isSuccess }
            // On failure, let the person try again.
            if (!signedOut) local.update { it.copy(isLoggingOut = false) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
