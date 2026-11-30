// NexaConfirmDialog - Confirmation dialog on SurfaceOverlay; destructive confirms use Danger.
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * NEXA confirm dialog. Container is SurfaceOverlay with 20dp corners. When [destructive] is
 * true the confirm action is a Danger button; otherwise it is a Text button. Back and outside
 * taps call [onDismiss].
 */
@Composable
fun NexaConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val colors = NexaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            NexaButton(
                text = confirmLabel,
                onClick = onConfirm,
                variant = if (destructive) NexaButtonVariant.Danger else NexaButtonVariant.Text,
            )
        },
        modifier = modifier,
        dismissButton = {
            NexaButton(text = dismissLabel, onClick = onDismiss, variant = NexaButtonVariant.Text)
        },
        icon = icon?.let { { NexaIcon(it, contentDescription = null) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surfaceOverlay,
        iconContentColor = if (destructive) colors.errorText else colors.onSurfaceMuted,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceMuted,
    )
}

@NexaPreviews
@Composable
private fun NexaConfirmDialogPreview() {
    NexaPreviewMatrix {
        NexaConfirmDialog(
            title = "Block this device?",
            body = "Messages from it will be ignored. You can unblock it later.",
            confirmLabel = "Block",
            dismissLabel = "Cancel",
            onConfirm = {},
            onDismiss = {},
            destructive = true,
            icon = NexaIcons.Block,
        )
    }
}
