// SafetyViewModel - Message security mode with guard dialogs, screen security and panic sign-out.
package com.asylo.nexa.feature.safety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Blueprint 5.16. The mode is written with [SettingsRepository.setMessagingSecurityMode]; the app
 * follows `messagingSecurityModeFlow` and applies it to DTN. Ghost always blocks screenshots.
 * Panic sign-out runs to completion even if this screen goes away.
 */
class SafetyViewModel(
    private val settings: SettingsRepository,
    networking: NetworkingRepository,
    messaging: MessagingRepository,
    private val uiPreferences: UiPreferencesRepository,
    private val session: SessionRepository,
) : ViewModel() {

    private data class Local(val dialog: SafetyDialog? = null, val panic: PanicState = PanicState.Idle)

    private data class Counts(val trusted: Int, val pausedChats: Int)

    private val local = MutableStateFlow(Local())

    private val counts = combine(
        networking.peerContacts,
        messaging.observeConversationSummaries()
            .onStart { emit(emptyList()) }
            .catch { emit(emptyList()) },
    ) { contacts, summaries -> countsOf(contacts, summaries) }.distinctUntilChanged()

    private val isGhost = session.session
        .map { (it as? SessionState.SignedIn)?.account?.type == AccountType.GHOST }
        .distinctUntilChanged()

    val state: StateFlow<SafetyUiState> = combine(
        settings.messagingSecurityModeFlow,
        counts,
        isGhost,
        uiPreferences.screenSecurity,
        local,
    ) { mode, counts, ghost, screenSecurity, local ->
        SafetyUiState(
            isGhost = ghost,
            securityMode = mode,
            trustedCount = counts.trusted,
            untrustedChatCount = counts.pausedChats,
            screenSecurity = ghost || screenSecurity,
            screenSecurityLocked = ghost,
            dialog = local.dialog,
            panic = local.panic,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        SafetyUiState(securityMode = settings.messagingSecurityModeFlow.value),
    )

    fun onAction(action: SafetyAction) {
        when (action) {
            is SafetyAction.SelectMode -> selectMode(action.mode)
            SafetyAction.ConfirmDialog -> confirmDialog()
            SafetyAction.DismissDialog -> local.update { it.copy(dialog = null) }
            is SafetyAction.SetScreenSecurity -> if (!state.value.screenSecurityLocked) {
                uiPreferences.setScreenSecurity(action.enabled)
            }
            SafetyAction.Panic -> panic()
        }
    }

    private fun selectMode(mode: MessagingSecurityMode) {
        val current = state.value
        if (mode == current.securityMode) return
        val dialog = when (mode) {
            MessagingSecurityMode.OPEN -> SafetyDialog.BackToOpen
            MessagingSecurityMode.REQUIRE_TRUSTED -> if (current.trustedCount == 0) {
                SafetyDialog.NoTrustedContacts
            } else {
                SafetyDialog.SomeTrusted(current.trustedCount, current.untrustedChatCount)
            }
        }
        local.update { it.copy(dialog = dialog) }
    }

    private fun confirmDialog() {
        val target = when (local.value.dialog) {
            null -> return
            SafetyDialog.BackToOpen -> MessagingSecurityMode.OPEN
            SafetyDialog.NoTrustedContacts, is SafetyDialog.SomeTrusted -> MessagingSecurityMode.REQUIRE_TRUSTED
        }
        settings.setMessagingSecurityMode(target)
        local.update { it.copy(dialog = null) }
    }

    private fun panic() {
        if (local.value.panic == PanicState.Running) return
        local.update { it.copy(panic = PanicState.Running, dialog = null) }
        viewModelScope.launch {
            // The session store (and this ViewModel) is cleared once signed out; finish regardless.
            val signedOut = withContext(NonCancellable) { runCatching { session.signOut(SignOutMode.PANIC) }.isSuccess }
            // On failure, let the person try again.
            if (!signedOut) local.update { it.copy(panic = PanicState.Idle) }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        private fun countsOf(contacts: Map<String, PeerProfile>, summaries: List<ConversationSummary>): Counts {
            val trusted = contacts.values.count { it.visibility == PeerVisibility.TRUSTED }
            val paused = summaries.map { it.peerDeviceId }.distinct().count { peer ->
                val visibility = contacts[peer]?.visibility
                visibility != PeerVisibility.TRUSTED && visibility != PeerVisibility.BLOCKED
            }
            return Counts(trusted, paused)
        }
    }
}
