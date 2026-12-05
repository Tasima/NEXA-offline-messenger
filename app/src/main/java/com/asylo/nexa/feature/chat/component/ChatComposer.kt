// ChatComposer - Message composer (attach, text, mic, relay-window chip, send) and the gates replacing it.
package com.asylo.nexa.feature.chat.component

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.feature.chat.SendBlock

/** Test tags of the composer input and its send button. */
const val CHAT_COMPOSER_INPUT_TAG = "chat_composer_input"
const val CHAT_SEND_TAG = "chat_send"

/**
 * Sticky composer on Surface; `navigationBarsPadding` + `imePadding` keep it above the system
 * bars and keyboard. Enter inserts a newline (multi-line field); only the send button sends.
 * Attach and mic are honest placeholders. The "1h" chip never cycles: it explains the relay window.
 */
@Composable
internal fun ChatComposer(
    draft: TextFieldState,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onMic: () -> Unit,
    onRelayWindow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val canSend by remember(draft) { derivedStateOf { draft.text.isNotBlank() } }
    Surface(modifier = modifier.fillMaxWidth(), color = colors.surface) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            IconButton(onClick = onAttach) {
                NexaIcon(NexaIcons.AttachFile, stringResource(R.string.chat_composer_attach), tint = colors.onSurfaceMuted)
            }
            TextField(
                state = draft,
                modifier = Modifier
                    .weight(1f)
                    .testTag(CHAT_COMPOSER_INPUT_TAG),
                placeholder = { Text(stringResource(R.string.chat_composer_hint)) },
                trailingIcon = {
                    IconButton(onClick = onMic) {
                        NexaIcon(NexaIcons.Mic, stringResource(R.string.chat_composer_mic), tint = colors.onSurfaceMuted)
                    }
                },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 6),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceElevated,
                    unfocusedContainerColor = colors.surfaceElevated,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = colors.onSurface,
                    unfocusedTextColor = colors.onSurface,
                    cursorColor = colors.primary,
                    focusedPlaceholderColor = colors.onSurfaceMuted,
                    unfocusedPlaceholderColor = colors.onSurfaceMuted,
                ),
            )
            RelayWindowChip(onClick = onRelayWindow)
            SendButton(enabled = canSend, onClick = onSend)
        }
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val colors = NexaTheme.colors
    val disabledReason = stringResource(R.string.chat_composer_send_disabled)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .testTag(CHAT_SEND_TAG)
            .semantics { if (!enabled) stateDescription = disabledReason },
    ) {
        NexaIcon(
            NexaIcons.Send,
            stringResource(R.string.chat_composer_send),
            tint = if (enabled) colors.primary else colors.outline,
        )
    }
}

/** "schedule 1h": a fixed, non-cycling relay-window chip that opens the explanation sheet. */
@Composable
private fun RelayWindowChip(onClick: () -> Unit) {
    val colors = NexaTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val spoken = stringResource(R.string.chat_composer_relay_window_spoken)
    val action = stringResource(R.string.chat_composer_relay_window_action)
    // 48dp touch target around a smaller visual pill.
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .nexaFocusRing(shape)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, colors.outlineVariant, shape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NexaIcon(NexaIcons.Schedule, contentDescription = null, tint = colors.onSurfaceMuted, size = 16.dp)
            Text(
                stringResource(R.string.chat_composer_relay_window),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurface,
            )
        }
    }
}

/**
 * Replaces the composer when nothing can be sent: Blocked [Unblock]; Trusted-only and not trusted
 * [Verify & trust] [Use Open mode]; trusted but no key [Connect now].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComposerGate(
    block: SendBlock,
    peerName: String,
    isConnecting: Boolean,
    onVerify: () -> Unit,
    onOpenSafety: () -> Unit,
    onConnect: () -> Unit,
    onUnblock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val (icon, message) = when (block) {
        SendBlock.Blocked -> NexaIcons.Block to stringResource(R.string.chat_gate_blocked)
        SendBlock.NotTrusted -> NexaIcons.GppMaybe to stringResource(R.string.chat_gate_not_trusted, peerName)
        SendBlock.NoKey -> NexaIcons.Key to stringResource(R.string.chat_gate_no_key, peerName)
    }
    Surface(modifier = modifier.fillMaxWidth(), color = colors.surface) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .heightIn(min = 48.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                NexaIcon(icon, contentDescription = null, tint = colors.onSurfaceMuted, size = 20.dp)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (block) {
                    SendBlock.Blocked -> NexaButton(
                        text = stringResource(R.string.chat_gate_unblock),
                        onClick = onUnblock,
                        variant = NexaButtonVariant.Secondary,
                    )
                    SendBlock.NotTrusted -> {
                        NexaButton(
                            text = stringResource(R.string.chat_gate_use_open),
                            onClick = onOpenSafety,
                            variant = NexaButtonVariant.Text,
                        )
                        NexaButton(
                            text = stringResource(R.string.chat_gate_verify),
                            onClick = onVerify,
                            leadingIcon = NexaIcons.VerifiedUser,
                        )
                    }
                    SendBlock.NoKey -> NexaButton(
                        text = stringResource(R.string.chat_gate_connect),
                        onClick = onConnect,
                        loading = isConnecting,
                        leadingIcon = NexaIcons.Bluetooth,
                    )
                }
            }
        }
    }
}
