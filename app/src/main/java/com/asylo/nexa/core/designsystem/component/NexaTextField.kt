// NexaTextField - TextFieldState-based outlined text field and secure (password) field.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Outlined text field bound to a ViewModel-owned [TextFieldState]. The label stays visible
 * (it floats rather than disappearing), errors are exposed through `semantics { error() }`,
 * and [contentType] feeds autofill.
 */
@Composable
fun NexaTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    inputTransformation: InputTransformation? = null,
    contentType: ContentType? = null,
) {
    OutlinedTextField(
        state = state,
        modifier = modifier.fieldSemantics(isError, supportingText, contentType),
        enabled = enabled,
        label = { Text(label) },
        trailingIcon = trailing,
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        inputTransformation = inputTransformation,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = MaterialTheme.shapes.medium,
        colors = nexaTextFieldColors(),
    )
}

/**
 * Password field: `OutlinedSecureTextField` with a reveal toggle (48dp icon button labelled
 * "Show password" / "Hide password"). The reveal state is UI-only and passwords are never saved.
 */
@Composable
fun NexaSecureTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    contentType: ContentType? = ContentType.Password,
) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    OutlinedSecureTextField(
        state = state,
        modifier = modifier.fieldSemantics(isError, supportingText, contentType),
        enabled = enabled,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { revealed = !revealed }) {
                NexaIcon(
                    icon = if (revealed) NexaIcons.VisibilityOff else NexaIcons.Visibility,
                    contentDescription = stringResource(
                        if (revealed) R.string.common_hide_password else R.string.common_show_password,
                    ),
                )
            }
        },
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        inputTransformation = inputTransformation,
        textObfuscationMode = if (revealed) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.RevealLastTyped
        },
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = MaterialTheme.shapes.medium,
        colors = nexaTextFieldColors(),
    )
}

private fun Modifier.fieldSemantics(
    isError: Boolean,
    supportingText: String?,
    contentType: ContentType?,
): Modifier = semantics {
    if (isError) error(supportingText.orEmpty())
    if (contentType != null) this.contentType = contentType
}

@Composable
private fun nexaTextFieldColors(): TextFieldColors {
    val c = NexaTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.onSurface,
        unfocusedTextColor = c.onSurface,
        focusedBorderColor = c.primary,
        unfocusedBorderColor = c.outline,
        disabledBorderColor = c.outlineVariant,
        errorBorderColor = c.error,
        focusedLabelColor = c.primary,
        unfocusedLabelColor = c.onSurfaceMuted,
        errorLabelColor = c.errorText,
        cursorColor = c.primary,
        errorCursorColor = c.errorText,
        focusedSupportingTextColor = c.onSurfaceMuted,
        unfocusedSupportingTextColor = c.onSurfaceMuted,
        errorSupportingTextColor = c.errorText,
        focusedTrailingIconColor = c.onSurfaceMuted,
        unfocusedTrailingIconColor = c.onSurfaceMuted,
        errorTrailingIconColor = c.errorText,
    )
}

@NexaPreviews
@Composable
private fun NexaTextFieldPreview() {
    NexaPreviewMatrix {
        NexaTextField(
            state = rememberTextFieldState("amara"),
            label = "Username",
            supportingText = "3 to 20 characters",
            modifier = Modifier.fillMaxWidth(),
            contentType = ContentType.Username,
        )
        NexaSecureTextField(
            state = rememberTextFieldState("secret"),
            label = "Password",
            isError = true,
            supportingText = "Wrong password",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
