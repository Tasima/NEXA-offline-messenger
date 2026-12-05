// ForgotPasswordSheet - Honest "passwords can't be recovered" sheet with the two ways forward.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.GhostNexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * "Passwords can't be recovered: there's no server." Offers a new account, Ghost, or Close.
 * Back dismisses (NexaModalBottomSheet).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ForgotPasswordSheet(
    onCreateAccount: () -> Unit,
    onGoGhost: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = dimens.spaceXl, vertical = dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
        ) {
            Text(
                text = stringResource(R.string.onboarding_forgot_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.onboarding_forgot_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            NexaButton(
                text = stringResource(R.string.onboarding_forgot_create),
                onClick = onCreateAccount,
                modifier = Modifier.fillMaxWidth(),
                variant = NexaButtonVariant.Secondary,
            )
            NexaButton(
                text = stringResource(R.string.onboarding_forgot_ghost),
                onClick = onGoGhost,
                modifier = Modifier.fillMaxWidth(),
                variant = NexaButtonVariant.Secondary,
                leadingIcon = NexaIcons.VisibilityOff,
            )
            NexaButton(
                text = stringResource(R.string.common_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                variant = NexaButtonVariant.Text,
            )
        }
    }
}

/** Violet label colour for "Go Ghost" shortcuts shown on the (NeonBlue) Standard screen. */
internal val GhostShortcutColor = GhostNexaColors.accent
