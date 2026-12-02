// SettingsUiState - State, actions and permission-row models of the Settings screen.
package com.asylo.nexa.feature.settings

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.permissions.PermissionStatus

/**
 * @property rememberMe "Stay signed in" for this account (remember-me on and this user remembered).
 * @property rememberMeLocked Ghost accounts always stay signed in (they have no password).
 */
@Immutable
data class SettingsUiState(
    val account: SettingsAccountUi? = null,
    val rememberMe: Boolean = false,
    val rememberMeLocked: Boolean = false,
    val securityMode: MessagingSecurityMode = MessagingSecurityMode.OPEN,
    val reduceMotion: ReduceMotion = ReduceMotion.System,
    val showLogoutConfirm: Boolean = false,
    val isLoggingOut: Boolean = false,
)

/** @property ghostFingerprint the device's Short fingerprint, shown for Ghost accounts only. */
@Immutable
data class SettingsAccountUi(
    val isGhost: Boolean,
    val displayName: String,
    val username: String,
    val ghostFingerprint: String?,
)

/**
 * One runtime-permission row. Built by the route from `rememberPermissionState`, because the
 * permission state is bound to the Activity (launcher, rationale), not to the ViewModel.
 */
@Immutable
data class PermissionRowUi(val kind: PermissionKind, val status: PermissionStatus)

enum class PermissionKind { Nearby, Camera, Notifications }

sealed interface SettingsAction {
    data class SetRememberMe(val enabled: Boolean) : SettingsAction
    data class SetReduceMotion(val value: ReduceMotion) : SettingsAction
    data object LogoutClicked : SettingsAction
    data object ConfirmLogout : SettingsAction
    data object DismissLogout : SettingsAction
}
