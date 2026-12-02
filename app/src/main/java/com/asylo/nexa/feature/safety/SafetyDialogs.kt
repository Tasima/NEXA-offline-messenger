// SafetyDialogs - Guard dialogs shown before the message security mode changes.
package com.asylo.nexa.feature.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme

@Composable
internal fun SafetyDialogs(dialog: SafetyDialog?, onAction: (SafetyAction) -> Unit, onVerifySomeone: () -> Unit) {
    val dismiss = { onAction(SafetyAction.DismissDialog) }
    val confirm = { onAction(SafetyAction.ConfirmDialog) }
    when (dialog) {
        null -> Unit
        SafetyDialog.NoTrustedContacts -> NoTrustedContactsDialog(
            onVerifySomeone = {
                dismiss()
                onVerifySomeone()
            },
            onTurnOnAnyway = confirm,
            onDismiss = dismiss,
        )
        is SafetyDialog.SomeTrusted -> {
            val trusted = pluralStringResource(R.plurals.safety_guard_some_trusted, dialog.trusted, dialog.trusted)
            val others = if (dialog.pausedChats > 0) {
                pluralStringResource(R.plurals.safety_guard_some_paused, dialog.pausedChats, dialog.pausedChats)
            } else {
                stringResource(R.string.safety_guard_others_wait)
            }
            NexaConfirmDialog(
                title = stringResource(R.string.safety_guard_some_title),
                body = "$trusted $others",
                confirmLabel = stringResource(R.string.safety_guard_turn_on),
                dismissLabel = stringResource(R.string.common_cancel),
                onConfirm = confirm,
                onDismiss = dismiss,
                icon = NexaIcons.Lock,
            )
        }
        SafetyDialog.BackToOpen -> NexaConfirmDialog(
            title = stringResource(R.string.safety_guard_open_title),
            body = stringResource(R.string.safety_guard_open_body),
            confirmLabel = stringResource(R.string.safety_guard_open_confirm),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = confirm,
            onDismiss = dismiss,
            icon = NexaIcons.LockOpen,
        )
    }
}

/**
 * Three choices, so it can't use NexaConfirmDialog: Verify someone (primary path),
 * Turn on anyway, Cancel. Same container, shape and colours as NexaConfirmDialog.
 */
@Composable
private fun NoTrustedContactsDialog(onVerifySomeone: () -> Unit, onTurnOnAnyway: () -> Unit, onDismiss: () -> Unit) {
    val colors = NexaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NexaButton(
                    text = stringResource(R.string.safety_guard_verify_someone),
                    onClick = onVerifySomeone,
                    variant = NexaButtonVariant.Text,
                )
                NexaButton(
                    text = stringResource(R.string.safety_guard_turn_on_anyway),
                    onClick = onTurnOnAnyway,
                    variant = NexaButtonVariant.Text,
                )
                NexaButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = onDismiss,
                    variant = NexaButtonVariant.Text,
                )
            }
        },
        icon = { NexaIcon(NexaIcons.GppMaybe, contentDescription = null) },
        title = { Text(stringResource(R.string.safety_guard_none_title), style = MaterialTheme.typography.headlineSmall) },
        text = { Text(stringResource(R.string.safety_guard_none_body), style = MaterialTheme.typography.bodyMedium) },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surfaceOverlay,
        iconContentColor = colors.onSurfaceMuted,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceMuted,
    )
}
