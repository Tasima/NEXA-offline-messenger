// SettingsScreen - Stateless Settings screen (blueprint 5.15).
package com.asylo.nexa.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.permissions.PermissionStatus

/** Installed version from PackageManager. */
@Immutable
data class AppVersionUi(val name: String, val code: Long)

/**
 * Settings. [permissions] and [appVersion] come from the route (Activity-bound); everything else
 * from [state]. [onPermissionAction] requests the permission, or opens app settings when Android
 * no longer shows the dialog.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    permissions: List<PermissionRowUi>,
    appVersion: AppVersionUi?,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenSafety: () -> Unit,
    onOpenAbout: () -> Unit,
    onPermissionAction: (PermissionKind) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    Column(modifier = modifier.fillMaxSize().background(colors.background)) {
        NexaTopBar(title = stringResource(R.string.settings_title), onNavigate = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(bottom = 24.dp),
        ) {
            SectionHeader(stringResource(R.string.settings_section_account))
            AccountSection(state = state, onAction = onAction, onOpenProfileEdit = onOpenProfileEdit)

            SectionHeader(stringResource(R.string.settings_section_security))
            SettingsRow(
                title = stringResource(R.string.settings_message_security),
                subtitle = stringResource(
                    if (state.securityMode == MessagingSecurityMode.REQUIRE_TRUSTED) {
                        R.string.settings_security_trusted
                    } else {
                        R.string.settings_security_open
                    },
                ),
                icon = if (state.securityMode == MessagingSecurityMode.REQUIRE_TRUSTED) NexaIcons.Lock else NexaIcons.LockOpen,
                trailing = SettingsTrailing.Chevron,
                onClick = onOpenSafety,
            )

            SectionHeader(stringResource(R.string.settings_section_permissions))
            permissions.forEach { row -> PermissionRow(row = row, onAction = { onPermissionAction(row.kind) }) }

            SectionHeader(stringResource(R.string.settings_section_notifications))
            SettingsRow(
                title = stringResource(R.string.settings_message_alerts),
                subtitle = stringResource(R.string.settings_message_alerts_body),
                icon = NexaIcons.NotificationsOff,
            )
            SettingsRow(
                title = stringResource(R.string.settings_notification_settings),
                subtitle = stringResource(R.string.settings_notification_settings_body),
                icon = NexaIcons.Notifications,
                trailing = SettingsTrailing.Chevron,
                onClick = onOpenNotificationSettings,
            )

            SectionHeader(stringResource(R.string.settings_section_accessibility))
            ReduceMotionGroup(selected = state.reduceMotion, onSelect = { onAction(SettingsAction.SetReduceMotion(it)) })

            SectionHeader(stringResource(R.string.settings_section_mesh))
            SettingsRow(
                title = stringResource(R.string.settings_relay_window),
                subtitle = stringResource(R.string.settings_relay_window_value),
                icon = NexaIcons.Schedule,
            )
            SettingsRow(
                title = stringResource(R.string.settings_history),
                subtitle = stringResource(R.string.settings_history_value),
                icon = NexaIcons.History,
            )

            SectionHeader(stringResource(R.string.settings_section_about))
            SettingsRow(
                title = stringResource(R.string.settings_about_nexa),
                subtitle = appVersion?.let { stringResource(R.string.settings_version, it.name, it.code) },
                icon = NexaIcons.Info,
                trailing = SettingsTrailing.Chevron,
                onClick = onOpenAbout,
            )
            Text(
                text = stringResource(R.string.settings_storage_note),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
        }
    }
    if (state.showLogoutConfirm) {
        val ghost = state.account?.isGhost == true
        NexaConfirmDialog(
            title = stringResource(if (ghost) R.string.settings_logout_ghost_title else R.string.settings_logout_title),
            body = stringResource(if (ghost) R.string.settings_logout_ghost_body else R.string.settings_logout_body),
            confirmLabel = stringResource(if (ghost) R.string.settings_sign_out_ghost else R.string.settings_log_out),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(SettingsAction.ConfirmLogout) },
            onDismiss = { onAction(SettingsAction.DismissLogout) },
            destructive = true,
            icon = NexaIcons.Logout,
        )
    }
}

@NexaPreviews
@Composable
private fun SettingsScreenPreview() {
    NexaPreviewMatrix {
        SettingsScreen(
            state = SettingsUiState(
                account = SettingsAccountUi(isGhost = false, displayName = "Amara Okafor", username = "amara", ghostFingerprint = null),
                rememberMe = true,
            ),
            permissions = listOf(
                PermissionRowUi(PermissionKind.Nearby, PermissionStatus.Granted),
                PermissionRowUi(PermissionKind.Camera, PermissionStatus.NotRequested),
                PermissionRowUi(PermissionKind.Notifications, PermissionStatus.PermanentlyDenied),
            ),
            appVersion = AppVersionUi("1.0", 1),
            onAction = {},
            onBack = {},
            onOpenProfileEdit = {},
            onOpenSafety = {},
            onOpenAbout = {},
            onPermissionAction = {},
            onOpenNotificationSettings = {},
        )
    }
}
