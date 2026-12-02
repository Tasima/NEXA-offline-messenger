// SafetyScreen - Stateless Safety screen: message security, screen security, panic, coming soon.
package com.asylo.nexa.feature.safety

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.HoldToConfirmButton
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRadioGroup
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.MessagingSecurityMode

private const val BULLET = "•"

/**
 * Safety (blueprint 5.16). [onVerifySomeone] closes the "no trusted contacts" guard and leaves
 * to find someone to verify.
 */
@Composable
fun SafetyScreen(
    state: SafetyUiState,
    onAction: (SafetyAction) -> Unit,
    onBack: () -> Unit,
    onVerifySomeone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    Column(modifier = modifier.fillMaxSize().background(colors.background)) {
        NexaTopBar(title = stringResource(R.string.safety_title), onNavigate = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(bottom = 24.dp),
        ) {
            SectionHeader(stringResource(R.string.safety_section_message_security))
            SettingsRadioGroup {
                SettingsRow(
                    title = stringResource(R.string.safety_mode_open),
                    subtitle = stringResource(R.string.safety_mode_open_body),
                    icon = NexaIcons.LockOpen,
                    trailing = SettingsTrailing.Radio(state.securityMode == MessagingSecurityMode.OPEN),
                    onClick = { onAction(SafetyAction.SelectMode(MessagingSecurityMode.OPEN)) },
                    enabled = state.panic == PanicState.Idle,
                )
                SettingsRow(
                    title = stringResource(R.string.safety_mode_trusted),
                    subtitle = pluralStringResource(R.plurals.safety_mode_trusted_body, state.trustedCount, state.trustedCount),
                    icon = NexaIcons.Lock,
                    trailing = SettingsTrailing.Radio(state.securityMode == MessagingSecurityMode.REQUIRE_TRUSTED),
                    onClick = { onAction(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED)) },
                    enabled = state.panic == PanicState.Idle,
                )
            }
            Text(
                text = stringResource(R.string.safety_incoming_note),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )

            SectionHeader(stringResource(R.string.safety_section_screen))
            SettingsRow(
                title = stringResource(R.string.safety_block_screenshots),
                subtitle = stringResource(
                    if (state.screenSecurityLocked) R.string.safety_block_screenshots_ghost else R.string.safety_block_screenshots_body,
                ),
                icon = NexaIcons.VisibilityOff,
                trailing = SettingsTrailing.Switch(state.screenSecurity) { onAction(SafetyAction.SetScreenSecurity(it)) },
                enabled = !state.screenSecurityLocked,
            )

            SectionHeader(stringResource(R.string.safety_section_emergency))
            PanicCard(
                running = state.panic == PanicState.Running,
                isGhost = state.isGhost,
                onPanic = { onAction(SafetyAction.Panic) },
            )

            SectionHeader(stringResource(R.string.safety_section_coming_soon))
            ComingSoonRow(R.string.safety_soon_wipe, R.string.safety_soon_wipe_body)
            ComingSoonRow(
                R.string.safety_soon_app_lock,
                if (state.isGhost) R.string.safety_soon_app_lock_body_ghost else R.string.safety_soon_app_lock_body,
            )
            ComingSoonRow(R.string.safety_soon_disappearing, R.string.safety_soon_disappearing_body)
        }
    }
    SafetyDialogs(dialog = state.dialog, onAction = onAction, onVerifySomeone = onVerifySomeone)
}

/**
 * Panic sign-out (1dp Error outline): what it does, what it doesn't, and a hold-to-confirm
 * control. A Ghost has no password and resumes with one tap from Welcome, so for Ghost the card
 * and the confirm text say that signing out doesn't keep anyone holding the phone out.
 */
@Composable
private fun PanicCard(running: Boolean, isGhost: Boolean, onPanic: () -> Unit) {
    val colors = NexaTheme.colors
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.error, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NexaIcon(NexaIcons.Emergency, contentDescription = null, tint = colors.error)
            Text(stringResource(R.string.safety_panic_title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        }
        Text(stringResource(R.string.safety_panic_intro), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        listOf(
            R.string.safety_panic_step_radios,
            R.string.safety_panic_step_sign_out,
            R.string.safety_panic_step_auto_login,
        ).forEach { step ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = BULLET,
                    modifier = Modifier.clearAndSetSemantics { },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
                Text(stringResource(step), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }
        }
        Text(
            text = stringResource(R.string.safety_panic_limit),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        if (isGhost) {
            Text(
                text = stringResource(R.string.safety_panic_ghost_resume),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
        }
        if (running) {
            Text(
                text = stringResource(R.string.safety_panic_running),
                modifier = Modifier.padding(vertical = 16.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurface,
            )
        } else {
            HoldToConfirmButton(
                text = stringResource(R.string.safety_panic_hold),
                onConfirmed = onPanic,
                modifier = Modifier.padding(top = 8.dp),
                confirmBody = stringResource(
                    if (isGhost) R.string.safety_panic_confirm_body_ghost else R.string.safety_panic_confirm_body,
                ),
            )
        }
    }
}

/** Focusable "Soon" row: names the missing feature and what not to assume meanwhile. */
@Composable
private fun ComingSoonRow(@StringRes title: Int, @StringRes body: Int) {
    SettingsRow(
        title = stringResource(title),
        subtitle = stringResource(body),
        modifier = Modifier.semantics(mergeDescendants = true) {},
        notAvailable = true,
    )
}

@NexaPreviews
@Composable
private fun SafetyScreenPreview() {
    NexaPreviewMatrix {
        SafetyScreen(
            state = SafetyUiState(trustedCount = 2, untrustedChatCount = 1),
            onAction = {},
            onBack = {},
            onVerifySomeone = {},
        )
    }
}
