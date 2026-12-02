// ChangePasswordScreen - Stateless Change password: three secure fields with field-level errors.
package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaSecureTextField
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NotAvailableScreen
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.UiText

/** The three ViewModel-owned password fields. */
class ChangePasswordFields(val current: TextFieldState, val new: TextFieldState, val confirm: TextFieldState)

@Composable
fun ChangePasswordScreen(
    state: ChangePasswordUiState,
    fields: ChangePasswordFields,
    onAction: (ChangePasswordAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = stringResource(R.string.identity_password_title)
    if (state.isGhost) {
        NotAvailableScreen(
            title = title,
            body = stringResource(R.string.identity_password_ghost_body),
            onBack = onBack,
            modifier = modifier,
        )
        return
    }
    val colors = NexaTheme.colors
    Scaffold(
        modifier = modifier,
        topBar = { NexaTopBar(title = title, onNavigate = onBack) },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexaIcon(NexaIcons.Info, contentDescription = null, tint = colors.onSurfaceMuted, size = 20.dp)
                Text(
                    text = stringResource(R.string.identity_password_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
            }
            PasswordField(
                field = fields.current,
                label = stringResource(R.string.identity_password_current),
                error = state.currentError,
                enabled = state.editable,
                imeAction = ImeAction.Next,
                contentType = ContentType.Password,
            )
            PasswordField(
                field = fields.new,
                label = stringResource(R.string.identity_password_new),
                error = state.newError,
                hint = pluralStringResource(
                    R.plurals.identity_password_new_hint,
                    UsernamePolicy.MIN_PASSWORD_LENGTH,
                    UsernamePolicy.MIN_PASSWORD_LENGTH,
                ),
                enabled = state.editable,
                imeAction = ImeAction.Next,
                contentType = ContentType.NewPassword,
            )
            PasswordField(
                field = fields.confirm,
                label = stringResource(R.string.identity_password_confirm),
                error = state.confirmError,
                enabled = state.editable,
                imeAction = ImeAction.Done,
                contentType = ContentType.NewPassword,
                onDone = { onAction(ChangePasswordAction.Submit) },
            )
            NexaButton(
                text = stringResource(R.string.identity_password_submit),
                onClick = { onAction(ChangePasswordAction.Submit) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.editable,
                loading = state.saving,
            )
        }
    }
}

@Composable
private fun PasswordField(
    field: TextFieldState,
    label: String,
    error: UiText?,
    enabled: Boolean,
    imeAction: ImeAction,
    contentType: ContentType,
    hint: String? = null,
    onDone: (() -> Unit)? = null,
) {
    NexaSecureTextField(
        state = field,
        label = label,
        modifier = Modifier.fillMaxWidth(),
        supportingText = error?.asString() ?: hint,
        isError = error != null,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        onKeyboardAction = onDone?.let { submit -> KeyboardActionHandler { submit() } },
        contentType = contentType,
    )
}

@NexaPreviews
@Composable
private fun ChangePasswordScreenPreview() {
    NexaTheme(reducedMotion = true) {
        ChangePasswordScreen(
            state = ChangePasswordUiState(
                currentError = UiText.Res(R.string.identity_password_incorrect),
                confirmError = UiText.Res(R.string.identity_password_mismatch),
            ),
            fields = ChangePasswordFields(TextFieldState("wrong"), TextFieldState("secret12"), TextFieldState("secret1")),
            onAction = {},
            onBack = {},
        )
    }
}
