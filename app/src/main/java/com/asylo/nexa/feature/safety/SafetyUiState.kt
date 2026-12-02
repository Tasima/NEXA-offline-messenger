// SafetyUiState - State and actions of the Safety screen (message and screen security, panic).
package com.asylo.nexa.feature.safety

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.domain.model.MessagingSecurityMode

/**
 * @property trustedCount peers this account trusts (verified codes).
 * @property untrustedChatCount conversations with peers that aren't trusted (blocked excluded);
 *   those chats pause in Trusted-only mode.
 * @property screenSecurity effective "Block screenshots" state (always on for Ghost).
 */
@Immutable
data class SafetyUiState(
    val isGhost: Boolean = false,
    val securityMode: MessagingSecurityMode = MessagingSecurityMode.OPEN,
    val trustedCount: Int = 0,
    val untrustedChatCount: Int = 0,
    val screenSecurity: Boolean = false,
    val screenSecurityLocked: Boolean = false,
    val dialog: SafetyDialog? = null,
    val panic: PanicState = PanicState.Idle,
)

/** Guard dialogs before the security mode changes (blueprint 5.16). */
@Immutable
sealed interface SafetyDialog {
    data object NoTrustedContacts : SafetyDialog
    data class SomeTrusted(val trusted: Int, val pausedChats: Int) : SafetyDialog
    data object BackToOpen : SafetyDialog
}

enum class PanicState { Idle, Running }

sealed interface SafetyAction {
    data class SelectMode(val mode: MessagingSecurityMode) : SafetyAction

    /** "Turn on" / "Turn on anyway" / "Switch to Open" in the open guard dialog. */
    data object ConfirmDialog : SafetyAction
    data object DismissDialog : SafetyAction
    data class SetScreenSecurity(val enabled: Boolean) : SafetyAction
    data object Panic : SafetyAction
}
