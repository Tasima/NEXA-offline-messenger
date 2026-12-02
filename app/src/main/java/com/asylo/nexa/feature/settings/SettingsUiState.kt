// SettingsUiState - State, actions and permission-row models of the Settings screen.
package com.asylo.nexa.feature.settings

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.FingerprintUi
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

/** @property ghostKey this device's key fingerprint, for Ghost accounts only (null otherwise). */
@Immutable
data class SettingsAccountUi(
    val isGhost: Boolean,
    val displayName: String,
    val username: String,
    val ghostKey: GhostKeyUi? = null,
)

/** The Ghost identity's fingerprint: still being read, not set up, or ready. */
@Immutable
sealed interface GhostKeyUi {
    data object Loading : GhostKeyUi
    data object Missing : GhostKeyUi
    data class Ready(val fingerprint: FingerprintUi) : GhostKeyUi
}

/**
 * One runtime-permission row. Built by the route from `rememberPermissionState`, because the
 * permission state is bound to the Activity (launcher, rationale), not to the ViewModel.
 *
 * @property turnedOffInSystem the permission is granted (or, below Android 13, not needed) but the
 *   app's notifications are switched off in system settings. Notifications only.
 */
@Immutable
data class PermissionRowUi(
    val kind: PermissionKind,
    val status: PermissionStatus,
    val turnedOffInSystem: Boolean = false,
)

enum class PermissionKind { Nearby, Camera, Notifications }

sealed interface SettingsAction {
    data class SetRememberMe(val enabled: Boolean) : SettingsAction
    data class SetReduceMotion(val value: ReduceMotion) : SettingsAction
    data object LogoutClicked : SettingsAction
    data object ConfirmLogout : SettingsAction
    data object DismissLogout : SettingsAction
}
