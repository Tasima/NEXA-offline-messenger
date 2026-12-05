// VerifyPeerSections - Key-changed banner, QR result and mismatch dialogs of the Verify screen.
package com.asylo.nexa.feature.peers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Test tags of the QR result icon, so tests can tell the neutral match from the warning. */
const val QR_RESULT_INFO_ICON_TAG = "verify_qr_info_icon"
const val QR_RESULT_WARNING_ICON_TAG = "verify_qr_warning_icon"

/**
 * ErrorContainer banner: their key changed while the screen was open. "Codes match" stays off
 * until [onAcknowledge] ("Got it"), so an earlier comparison can't be reused for the new key.
 */
@Composable
internal fun CodeChangedBanner(onAcknowledge: () -> Unit) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.errorContainer)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(NexaIcons.Warning, contentDescription = null, tint = colors.onErrorContainer, size = 20.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.verify_key_changed_while_open),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onErrorContainer,
            )
            Text(
                text = stringResource(R.string.verify_key_changed_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onErrorContainer,
            )
            NexaButton(
                text = stringResource(R.string.verify_key_changed_ack),
                onClick = onAcknowledge,
                modifier = Modifier.align(Alignment.End),
                variant = NexaButtonVariant.Text,
                containerColorOverride = colors.onErrorContainer,
            )
        }
    }
}

/** Neutral for a match (info glyph, no check, no Success colour); an ErrorContainer note otherwise. */
@Composable
internal fun QrCheckResult(check: QrCheck) {
    if (check == QrCheck.None) return
    val colors = NexaTheme.colors
    val same = check == QrCheck.SameDevice
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (same) {
                    Modifier.border(1.dp, colors.outlineVariant, shape)
                } else {
                    Modifier.background(colors.errorContainer)
                },
            )
            .padding(16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val tint = if (same) colors.onSurfaceMuted else colors.onErrorContainer
        NexaIcon(
            icon = if (same) NexaIcons.Info else NexaIcons.Warning,
            contentDescription = null,
            modifier = Modifier.testTag(if (same) QR_RESULT_INFO_ICON_TAG else QR_RESULT_WARNING_ICON_TAG),
            tint = tint,
            size = 20.dp,
        )
        Text(
            text = stringResource(if (same) R.string.verify_qr_same_device else R.string.verify_qr_different_device),
            style = MaterialTheme.typography.bodyMedium,
            color = if (same) colors.onSurface else colors.onErrorContainer,
        )
    }
}

/**
 * After "Codes don't match": offer Block. When the peer was trusted, trust has already been
 * removed, so the dialog says so and the alternative is to keep the device unverified.
 */
@Composable
internal fun MismatchDialogFor(dialog: MismatchDialog?, onAction: (VerifyPeerAction) -> Unit) {
    val trustRemoved = when (dialog) {
        null -> return
        MismatchDialog.OfferBlock -> false
        MismatchDialog.TrustRemoved -> true
    }
    NexaConfirmDialog(
        title = stringResource(if (trustRemoved) R.string.verify_mismatch_trust_removed_title else R.string.verify_mismatch_title),
        body = stringResource(if (trustRemoved) R.string.verify_mismatch_trust_removed_body else R.string.verify_mismatch_body),
        confirmLabel = stringResource(R.string.verify_mismatch_block),
        dismissLabel = stringResource(if (trustRemoved) R.string.verify_mismatch_keep_unverified else R.string.common_cancel),
        onConfirm = { onAction(VerifyPeerAction.ConfirmBlock) },
        onDismiss = { onAction(VerifyPeerAction.DismissDialog) },
        destructive = true,
        icon = NexaIcons.Block,
    )
}
