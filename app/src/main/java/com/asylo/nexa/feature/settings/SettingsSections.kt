// SettingsSections - Account, permission and reduce-motion sections of the Settings screen.
package com.asylo.nexa.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.SettingsRadioGroup
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.permissions.PermissionStatus

@Composable
internal fun AccountSection(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onOpenProfileEdit: () -> Unit,
) {
    val account = state.account ?: return
    if (account.isGhost) {
        GhostIdentityRow(account.ghostKey)
    } else {
        SettingsRow(
            title = account.displayName,
            subtitle = stringResource(R.string.settings_account_username, account.username),
            icon = NexaIcons.Person,
            trailing = SettingsTrailing.Chevron,
            onClick = onOpenProfileEdit,
        )
    }
    SettingsRow(
        title = stringResource(R.string.settings_stay_signed_in),
        subtitle = stringResource(
            if (state.rememberMeLocked) R.string.settings_stay_signed_in_ghost else R.string.settings_stay_signed_in_body,
        ),
        icon = NexaIcons.Key,
        trailing = SettingsTrailing.Switch(state.rememberMe) { onAction(SettingsAction.SetRememberMe(it)) },
        enabled = !state.rememberMeLocked && !state.isLoggingOut,
    )
    LogoutRow(
        label = stringResource(if (account.isGhost) R.string.settings_sign_out_ghost else R.string.settings_log_out),
        loggingOut = state.isLoggingOut,
        onClick = { onAction(SettingsAction.LogoutClicked) },
    )
}

/**
 * "Ghost identity" with this device's Short fingerprint: monospace and read group by group
 * (FingerprintText). Nothing under the title while the key is still being read.
 */
@Composable
private fun GhostIdentityRow(key: GhostKeyUi?) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NexaIcon(NexaIcons.VisibilityOff, contentDescription = null, tint = colors.onSurfaceMuted)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.settings_ghost_identity), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            when (key) {
                is GhostKeyUi.Ready -> FingerprintText(fp = key.fingerprint, color = colors.onSurfaceMuted)
                GhostKeyUi.Missing -> Text(
                    text = stringResource(R.string.settings_ghost_key_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
                GhostKeyUi.Loading, null -> Unit
            }
        }
    }
}

/** Destructive row in ErrorText (SettingsRow has no destructive style). */
@Composable
private fun LogoutRow(label: String, loggingOut: Boolean, onClick: () -> Unit) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .clickable(enabled = !loggingOut, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NexaIcon(NexaIcons.Logout, contentDescription = null, tint = colors.errorText)
        Text(
            text = if (loggingOut) stringResource(R.string.settings_signing_out) else label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.errorText,
        )
    }
}

/**
 * Text status (never a fake switch): Allowed; Not allowed + [Allow]; Blocked in system settings +
 * [Open settings]; Notifications turned off in system settings + [Open settings].
 */
@Composable
internal fun PermissionRow(row: PermissionRowUi, onAction: () -> Unit) {
    val colors = NexaTheme.colors
    val (title, icon) = when (row.kind) {
        PermissionKind.Nearby -> R.string.settings_permission_nearby to NexaIcons.Radar
        PermissionKind.Camera -> R.string.settings_permission_camera to NexaIcons.PhotoCamera
        PermissionKind.Notifications -> R.string.settings_permission_notifications to NexaIcons.Notifications
    }
    val status = when {
        row.turnedOffInSystem -> R.string.settings_notifications_turned_off
        row.status == PermissionStatus.Granted -> R.string.settings_permission_allowed
        row.status == PermissionStatus.PermanentlyDenied -> R.string.settings_permission_blocked
        else -> R.string.settings_permission_not_allowed
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NexaIcon(icon, contentDescription = null, tint = colors.onSurfaceMuted)
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(stringResource(status), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
        when {
            row.turnedOffInSystem || row.status == PermissionStatus.PermanentlyDenied -> NexaButton(
                text = stringResource(R.string.settings_permission_open_settings),
                onClick = onAction,
                variant = NexaButtonVariant.Text,
            )
            row.status == PermissionStatus.Granted -> Unit
            else -> NexaButton(
                text = stringResource(R.string.settings_permission_allow),
                onClick = onAction,
                variant = NexaButtonVariant.Text,
            )
        }
    }
}

@Composable
internal fun ReduceMotionGroup(selected: ReduceMotion, onSelect: (ReduceMotion) -> Unit) {
    Text(
        text = stringResource(R.string.settings_reduce_motion),
        // A heading, so a radio focused on its own ("On", "Off") is heard in context.
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = NexaTheme.colors.onSurface,
    )
    SettingsRadioGroup {
        ReduceMotion.entries.forEach { option ->
            SettingsRow(
                title = stringResource(
                    when (option) {
                        ReduceMotion.System -> R.string.settings_reduce_motion_system
                        ReduceMotion.On -> R.string.settings_reduce_motion_on
                        ReduceMotion.Off -> R.string.settings_reduce_motion_off
                    },
                ),
                subtitle = if (option == ReduceMotion.System) stringResource(R.string.settings_reduce_motion_system_body) else null,
                trailing = SettingsTrailing.Radio(selected == option),
                onClick = { onSelect(option) },
            )
        }
    }
}
