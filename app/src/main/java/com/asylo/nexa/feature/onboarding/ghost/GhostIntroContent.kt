// GhostIntroContent - Ghost intro step: what Ghost does, what it can't hide, acknowledgement, actions.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.fingerprintGroups
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme

private val DoesItems = listOf(
    R.string.ghost_setup_does_no_name,
    R.string.ghost_setup_does_screenshots,
    R.string.ghost_setup_does_share_image,
)

private val CantHideItems = listOf(
    R.string.ghost_setup_cant_device,
    R.string.ghost_setup_cant_handle,
    R.string.ghost_setup_cant_encryption,
    R.string.ghost_setup_cant_incoming,
    R.string.ghost_setup_cant_sign_out,
    R.string.ghost_setup_cant_backup,
)

/** Intro step. Creating a new identity needs the acknowledgement; resuming does not. */
@Composable
internal fun GhostIntroContent(
    state: GhostSetupUiState.Intro,
    onAction: (GhostSetupAction) -> Unit,
    onUseStandard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceL)) {
        Text(
            text = stringResource(R.string.ghost_setup_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceMuted,
        )
        BulletCard(
            title = stringResource(R.string.ghost_setup_does_title),
            items = DoesItems,
            icon = NexaIcons.Check,
            iconTint = colors.accent,
        )
        BulletCard(
            title = stringResource(R.string.ghost_setup_cant_title),
            items = CantHideItems,
            icon = NexaIcons.Info,
            iconTint = colors.onSurfaceMuted,
        )
        AcknowledgeRow(
            checked = state.acknowledged,
            onCheckedChange = { onAction(GhostSetupAction.Acknowledge(it)) },
        )
        val resumable = state.resumable
        if (resumable == null) {
            NexaButton(
                text = stringResource(R.string.ghost_setup_create),
                onClick = { onAction(GhostSetupAction.Create) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.acknowledged,
                containerColorOverride = colors.accent,
                leadingIcon = NexaIcons.VisibilityOff,
            )
        } else {
            Text(
                text = stringResource(R.string.ghost_setup_resume_note),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            ResumeButton(resumable = resumable, onClick = { onAction(GhostSetupAction.Resume) })
            NexaButton(
                text = stringResource(R.string.ghost_setup_start_new),
                onClick = { onAction(GhostSetupAction.StartNew) },
                modifier = Modifier.fillMaxWidth(),
                variant = NexaButtonVariant.Secondary,
                enabled = state.acknowledged,
            )
        }
        if (!state.acknowledged) {
            // Resume needs no acknowledgement; only creating or starting a new Ghost does.
            Text(
                text = stringResource(
                    if (resumable == null) R.string.ghost_setup_acknowledge_needed else R.string.ghost_setup_acknowledge_needed_new,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceMuted,
            )
        }
        NexaButton(
            text = stringResource(R.string.ghost_setup_use_standard),
            onClick = onUseStandard,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            variant = NexaButtonVariant.Text,
        )
    }
}

/** "Resume Ghost · A1B2 C3D4 E5F6 0718"; TalkBack reads the fingerprint group by group. */
@Composable
private fun ResumeButton(resumable: ResumableGhostUi, onClick: () -> Unit) {
    val fp = resumable.shortFingerprint
    val groups = fp?.let { fingerprintGroups(it, FingerprintForm.Short) }
    val label = if (groups != null) {
        stringResource(R.string.ghost_setup_resume, groups.joinToString(" "))
    } else {
        stringResource(R.string.ghost_setup_resume_plain)
    }
    val spoken = groups?.let { stringResource(R.string.ghost_setup_resume_spoken, fingerprintSpoken(it)) }
    NexaButton(
        text = label,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        containerColorOverride = NexaTheme.colors.accent,
    )
}

@Composable
private fun BulletCard(title: String, items: List<Int>, @DrawableRes icon: Int, iconTint: Color) {
    val colors = NexaTheme.colors
    NexaCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )
        Column(
            modifier = Modifier.padding(top = NexaTheme.dimens.spaceM),
            verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceM),
        ) {
            items.forEach { item -> Bullet(item, icon, iconTint) }
        }
    }
}

@Composable
private fun Bullet(@StringRes text: Int, @DrawableRes icon: Int, iconTint: Color) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceM),
    ) {
        NexaIcon(icon = icon, contentDescription = null, tint = iconTint, size = 20.dp)
        Text(
            text = stringResource(text),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = NexaTheme.colors.onSurface,
        )
    }
}

@Composable
private fun AcknowledgeRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NexaTheme.dimens.minTouch)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                checkmarkColor = colors.onAccent,
                uncheckedColor = colors.outline,
            ),
        )
        Text(
            text = stringResource(R.string.ghost_setup_acknowledge),
            modifier = Modifier.padding(start = NexaTheme.dimens.spaceS),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface,
        )
    }
}
