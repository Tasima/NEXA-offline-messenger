// StandardOnboardingScreen - Stateless Standard sign in / create account screen (NeonBlue accent).
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * StandardAuth (blueprint 5.2). The screen always renders in the Standard theme, whose accent is
 * NeonBlue: the selected mode, the primary CTA and "Stay signed in" use it; "Go Ghost" is violet.
 */
@Composable
fun StandardOnboardingScreen(
    state: StandardAuthUiState,
    username: TextFieldState,
    password: TextFieldState,
    confirmPassword: TextFieldState,
    onAction: (StandardAuthAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = stringResource(R.string.onboarding_auth_title),
                navigation = NexaTopBarNavigation.Back,
                onNavigate = onBack,
            )
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // The Scaffold padding already holds the navigation bar, which the IME inset includes.
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.spaceXl, vertical = dimens.spaceS),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceL),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_auth_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
                AuthModeToggle(mode = state.mode, onModeChange = { onAction(StandardAuthAction.ModeChange(it)) })
                AuthFields(
                    state = state,
                    username = username,
                    password = password,
                    confirmPassword = confirmPassword,
                    onAction = onAction,
                )
                RememberMeRow(
                    checked = state.rememberMe,
                    enabled = !state.isSubmitting,
                    onCheckedChange = { onAction(StandardAuthAction.RememberMe(it)) },
                )
                NexaButton(
                    text = stringResource(
                        if (state.isCreate) R.string.onboarding_auth_mode_create else R.string.onboarding_auth_mode_sign_in,
                    ),
                    onClick = { onAction(StandardAuthAction.Submit) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(StandardAuthTags.SUBMIT),
                    enabled = state.canSubmit || state.isSubmitting,
                    loading = state.isSubmitting,
                    containerColorOverride = colors.accent,
                )
                if (!state.isCreate) {
                    NexaButton(
                        text = stringResource(R.string.onboarding_auth_forgot),
                        onClick = { onAction(StandardAuthAction.Forgot) },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        variant = NexaButtonVariant.Text,
                    )
                }
                OrDivider()
                NexaButton(
                    text = stringResource(R.string.onboarding_auth_go_ghost),
                    onClick = { onAction(StandardAuthAction.GoGhost) },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    variant = NexaButtonVariant.Text,
                    leadingIcon = NexaIcons.VisibilityOff,
                    containerColorOverride = GhostShortcutColor,
                )
            }
        }
    }
    if (state.showForgotSheet) {
        ForgotPasswordSheet(
            onCreateAccount = { onAction(StandardAuthAction.ModeChange(StandardAuthMode.Create)) },
            onGoGhost = { onAction(StandardAuthAction.GoGhost) },
            onDismiss = { onAction(StandardAuthAction.DismissSheet) },
        )
    }
}

/** The whole row toggles (role Checkbox), so the 48dp target includes the label. */
@Composable
private fun RememberMeRow(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NexaTheme.dimens.minTouch)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                checkmarkColor = colors.onAccent,
                uncheckedColor = colors.outline,
            ),
        )
        Text(
            text = stringResource(R.string.onboarding_auth_remember),
            modifier = Modifier.padding(start = NexaTheme.dimens.spaceS),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
        )
    }
}

@NexaPreviews
@Composable
private fun StandardOnboardingScreenPreview() {
    NexaTheme(reducedMotion = true) {
        StandardOnboardingScreen(
            state = StandardAuthUiState(
                mode = StandardAuthMode.Create,
                usernameStatus = UsernameStatus.Available,
                canSubmit = true,
            ),
            username = rememberTextFieldState("amara"),
            password = rememberTextFieldState(),
            confirmPassword = rememberTextFieldState(),
            onAction = {},
            onBack = {},
        )
    }
}
