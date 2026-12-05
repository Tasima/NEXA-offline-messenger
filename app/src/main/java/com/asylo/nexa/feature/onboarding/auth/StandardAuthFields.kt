// StandardAuthFields - Mode toggle and the username / password fields of StandardAuth.
package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaSecureTextField
import com.asylo.nexa.core.designsystem.component.NexaTextField
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.util.UsernamePolicy

/** Test tags of the StandardAuth fields. */
object StandardAuthTags {
    const val USERNAME = "auth_username"
    const val PASSWORD = "auth_password"
    const val CONFIRM = "auth_confirm"
    const val SUBMIT = "auth_submit"
}

/**
 * Sign in | Create account as two connected toggle buttons (one selected at a time). Each is a
 * RadioButton for accessibility; the selected one also shows a check icon, never colour alone.
 */
@Composable
internal fun AuthModeToggle(mode: StandardAuthMode, onModeChange: (StandardAuthMode) -> Unit, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val toggleColors = ToggleButtonDefaults.colors(
        containerColor = colors.surfaceElevated,
        contentColor = colors.onSurface,
        disabledContainerColor = colors.surfaceElevated,
        disabledContentColor = colors.onSurfaceMuted,
        checkedContainerColor = colors.accent,
        checkedContentColor = colors.onAccent,
    )
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        StandardAuthMode.entries.forEachIndexed { index, item ->
            val checked = mode == item
            ToggleButton(
                checked = checked,
                onCheckedChange = { onModeChange(item) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = NexaTheme.dimens.minTouch)
                    .semantics { role = Role.RadioButton },
                shapes = if (index == 0) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                colors = toggleColors,
            ) {
                if (checked) {
                    NexaIcon(icon = NexaIcons.Check, contentDescription = null, size = 18.dp)
                }
                Text(
                    text = stringResource(
                        if (item == StandardAuthMode.SignIn) R.string.onboarding_auth_mode_sign_in else R.string.onboarding_auth_mode_create,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Username, password and (in Create mode) confirmation. IME Done on the last field submits. */
@Composable
internal fun AuthFields(
    state: StandardAuthUiState,
    username: TextFieldState,
    password: TextFieldState,
    confirmPassword: TextFieldState,
    onAction: (StandardAuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val submit = KeyboardActionHandler { onAction(StandardAuthAction.Submit) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceM)) {
        UsernameField(state = state, username = username, onAction = onAction)
        NexaSecureTextField(
            state = password,
            label = stringResource(R.string.onboarding_auth_password),
            modifier = Modifier.fillMaxWidth().testTag(StandardAuthTags.PASSWORD),
            supportingText = state.passwordError?.asString()
                ?: if (state.isCreate) {
                    pluralStringResource(
                        R.plurals.onboarding_auth_password_hint,
                        UsernamePolicy.MIN_PASSWORD_LENGTH,
                        UsernamePolicy.MIN_PASSWORD_LENGTH,
                    )
                } else {
                    null
                },
            isError = state.passwordError != null,
            enabled = !state.isSubmitting,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (state.isCreate) ImeAction.Next else ImeAction.Done,
            ),
            onKeyboardAction = if (state.isCreate) null else submit,
            contentType = if (state.isCreate) ContentType.NewPassword else ContentType.Password,
        )
        AnimatedVisibility(visible = state.isCreate) {
            NexaSecureTextField(
                state = confirmPassword,
                label = stringResource(R.string.onboarding_auth_confirm),
                modifier = Modifier.fillMaxWidth().testTag(StandardAuthTags.CONFIRM),
                supportingText = state.confirmError?.asString(),
                isError = state.confirmError != null,
                enabled = !state.isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onKeyboardAction = submit,
                contentType = ContentType.NewPassword,
            )
        }
    }
}

@Composable
private fun UsernameField(state: StandardAuthUiState, username: TextFieldState, onAction: (StandardAuthAction) -> Unit) {
    val colors = NexaTheme.colors
    val live = if (state.isCreate) state.usernameStatus else UsernameStatus.Idle
    val liveIsError = live == UsernameStatus.Taken || live == UsernameStatus.Reserved || live == UsernameStatus.Invalid
    val message = state.usernameError?.asString() ?: usernameStatusText(live, state.isCreate)
    val action = state.usernameErrorAction
        ?: if (live == UsernameStatus.Taken) UsernameErrorAction.SignInInstead else null
    Column {
        NexaTextField(
            state = username,
            label = stringResource(R.string.onboarding_auth_username),
            modifier = Modifier.fillMaxWidth().testTag(StandardAuthTags.USERNAME),
            supportingText = message,
            isError = state.usernameError != null || liveIsError,
            enabled = !state.isSubmitting,
            trailing = availabilityIndicator(live),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                // Usernames may use any script (UsernamePolicy), so never force an ASCII keyboard.
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
            ),
            contentType = if (state.isCreate) ContentType.NewUsername else ContentType.Username,
        )
        if (action != null) {
            NexaButton(
                text = stringResource(
                    if (action == UsernameErrorAction.SignInInstead) {
                        R.string.onboarding_auth_sign_in_instead
                    } else {
                        R.string.onboarding_auth_mode_create
                    },
                ),
                onClick = {
                    val target = if (action == UsernameErrorAction.SignInInstead) StandardAuthMode.SignIn else StandardAuthMode.Create
                    onAction(StandardAuthAction.ModeChange(target))
                },
                variant = NexaButtonVariant.Text,
                containerColorOverride = colors.accent,
            )
        }
    }
}

@Composable
private fun usernameStatusText(status: UsernameStatus, create: Boolean): String? = when (status) {
    UsernameStatus.Idle -> if (create) stringResource(R.string.onboarding_auth_username_hint) else null
    UsernameStatus.Checking -> stringResource(R.string.onboarding_auth_username_checking)
    UsernameStatus.Available -> stringResource(R.string.onboarding_auth_username_available)
    UsernameStatus.Taken -> stringResource(R.string.onboarding_auth_username_taken)
    UsernameStatus.Reserved -> stringResource(R.string.onboarding_auth_username_reserved)
    UsernameStatus.Invalid ->
        pluralStringResource(R.plurals.onboarding_auth_username_too_long, UsernamePolicy.MAX_LENGTH, UsernamePolicy.MAX_LENGTH)
    UsernameStatus.CheckFailed -> stringResource(R.string.onboarding_auth_username_check_failed)
}

/** Spinner while checking, a check when available; decorative (the supporting text says it). */
private fun availabilityIndicator(status: UsernameStatus): (@Composable () -> Unit)? = when (status) {
    UsernameStatus.Checking -> {
        {
            if (NexaTheme.motion.reduced) {
                NexaIcon(NexaIcons.HourglassBottom, contentDescription = null, tint = NexaTheme.colors.onSurfaceMuted)
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = NexaTheme.colors.onSurfaceMuted,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
    UsernameStatus.Available -> {
        { NexaIcon(NexaIcons.Check, contentDescription = null, tint = NexaTheme.colors.success) }
    }
    else -> null
}

/** Centre-aligned "or" between the form and the Ghost shortcut. */
@Composable
internal fun OrDivider(modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.onboarding_auth_or),
            style = MaterialTheme.typography.labelMedium,
            color = NexaTheme.colors.onSurfaceMuted,
        )
    }
}
