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
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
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
 *
 * While the text is obfuscated, accessibility services see only the mask (one bullet per char,
 * like a View password field): see [obfuscatedForAccessibility]. Once the person taps
 * "Show password" the real text is on screen and is exposed as with any other field.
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
        modifier = modifier
            .fieldSemantics(isError, supportingText, contentType)
            .obfuscatedForAccessibility(state, obfuscated = !revealed),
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
        textObfuscationCharacter = OBFUSCATION_CHAR,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = MaterialTheme.shapes.medium,
        colors = nexaTextFieldColors(),
    )
}

/** The bullet drawn for each hidden character and announced in its place (as Views do). */
internal const val OBFUSCATION_CHAR = '\u2022'

/** The accessibility form of a hidden secret: one [OBFUSCATION_CHAR] per UTF-16 char. */
internal fun obfuscationMask(text: CharSequence): String = OBFUSCATION_CHAR.toString().repeat(text.length)

/**
 * Compose's text field publishes its plaintext as `SemanticsProperties.EditableText`, and the
 * Android accessibility bridge copies that into `AccessibilityNodeInfo.text` and text-changed
 * events even while the field draws bullets; only `isPassword` reflects the obfuscation. This
 * semantics block replaces EditableText with the mask while [obfuscated].
 *
 * It must sit in the `modifier` handed to `OutlinedSecureTextField`: that modifier ends up on the
 * same layout node as the field's `TextFieldDecoratorModifier` but outside it, and a node's
 * semantics are collected from the innermost modifier outwards, so this later write wins. Nothing
 * else changes: the Password/IsPasswordObfuscated flags, the selection range (the mask has the
 * same length), and the SetText/InsertTextAtCursor/SetSelection actions stay as the field set them,
 * so TalkBack can still type, delete and hear the length. Autofill keeps the real value through
 * its separate FillableData property.
 *
 * Known limit, accepted: an edit that keeps the length (select one character, type another) leaves
 * the mask unchanged, and the bridge only sends TYPE_VIEW_TEXT_CHANGED for a changed property, so
 * TalkBack gives no typing echo for it where a View would. Any fix would have to leak something
 * about the text or fake a change, so it is left as is.
 */
private fun Modifier.obfuscatedForAccessibility(state: TextFieldState, obfuscated: Boolean): Modifier =
    semantics {
        if (obfuscated) editableText = AnnotatedString(obfuscationMask(state.text))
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
