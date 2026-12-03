// MessageInfoSheet - What NEXA knows (and can't know) about one message.
package com.asylo.nexa.feature.chat.info

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryStatusLabel
import com.asylo.nexa.core.designsystem.component.ephemeral.TtlIndicator
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.feature.chat.ChatItem
import com.asylo.nexa.feature.chat.PeerHeaderUi
import com.asylo.nexa.feature.chat.component.deliveryUiOf
import com.asylo.nexa.core.ui.messaging.formatFullDateTime

/** Test tag on the sheet content. */
const val MESSAGE_INFO_SHEET_TAG = "message_info_sheet"

/**
 * Message info (local state, not a route): preview, delivery state + caption, the relay-window
 * ring (queued only, bound to the real 1h window), sent/received time and the other party.
 * Notes per state come from [infoNoteRes] (not sent / still sending / can't confirm / sender unchecked).
 * Actions: Copy (sensitive) and Close; Retry for a local failure; Verify when Trusted-only refused it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MessageInfoSheet(
    bubble: ChatItem.Bubble,
    peer: PeerHeaderUi,
    peerName: String,
    nowMillis: Long,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onVerify: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NexaTheme.colors
    val context = LocalContext.current
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .testTag(MESSAGE_INFO_SHEET_TAG),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_info_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                text = bubble.text ?: stringResource(R.string.chat_unsupported_message),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (bubble.outgoing) colors.bubbleOutgoing else colors.surfaceOverlay, MaterialTheme.shapes.medium)
                    .padding(12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
            deliveryUiOf(bubble, nowMillis)?.let { delivery ->
                DeliveryStatusLabel(
                    state = delivery.state,
                    retrying = delivery.retrying,
                    timeLeft = delivery.timeLeft,
                    failureReason = delivery.failureReason,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val consumed = delivery.consumed
                if (consumed != null && delivery.timeLeft != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TtlIndicator(consumed = consumed, remainingLabel = delivery.timeLeft, size = 32.dp, stroke = 3.dp)
                        Text(
                            text = stringResource(R.string.chat_info_relay_window_left, delivery.timeLeft),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceMuted,
                        )
                    }
                }
            }
            val time = remember(bubble.timeMillis) { formatFullDateTime(context, bubble.timeMillis) }
            Text(
                text = stringResource(if (bubble.outgoing) R.string.chat_info_sent_at else R.string.chat_info_received_at, time),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Party(bubble.outgoing, peer, peerName)
            infoNoteRes(bubble).forEach { InfoNote(stringResource(it)) }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NexaButton(stringResource(R.string.common_close), onClick = onDismiss, variant = NexaButtonVariant.Text)
                if (bubble.failure == SendFailure.RECIPIENT_NOT_TRUSTED) {
                    NexaButton(stringResource(R.string.chat_info_verify), onClick = onVerify, variant = NexaButtonVariant.Secondary)
                }
                if (bubble.canRetry) {
                    NexaButton(stringResource(R.string.chat_retry), onClick = onRetry, variant = NexaButtonVariant.Secondary)
                }
                if (bubble.text != null) {
                    NexaButton(stringResource(R.string.chat_copy), onClick = onCopy, leadingIcon = NexaIcons.ContentCopy)
                }
            }
        }
    }
}

@Composable
private fun Party(outgoing: Boolean, peer: PeerHeaderUi, peerName: String) {
    val colors = NexaTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(if (outgoing) R.string.chat_info_to else R.string.chat_info_from),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (peer.isGhost) NexaIcon(NexaIcons.VisibilityOff, contentDescription = null, tint = colors.accent, size = 16.dp)
            if (!peer.titleIsFingerprint) {
                Text(peerName, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            }
        }
        peer.fingerprintHex?.let { hex ->
            FingerprintText(fp = FingerprintUi(hex), color = colors.onSurfaceMuted)
        }
    }
}

/**
 * What not to assume about [bubble]:
 * - Failed locally (never stored): it wasn't sent and lives only in memory. "Can't confirm when
 *   it reaches them" would imply it was sent, so it is left out.
 * - Still sending (local, no failure): the send runs in the app scope, so leaving doesn't stop it.
 * - Outgoing: NEXA can't confirm delivery. Incoming: the sender isn't checked.
 */
internal fun infoNoteRes(bubble: ChatItem.Bubble): List<Int> = when {
    bubble.canRetry -> listOf(R.string.chat_info_not_stored)
    bubble.local -> listOf(R.string.chat_info_still_sending, R.string.chat_info_cant_confirm)
    bubble.outgoing -> listOf(R.string.chat_info_cant_confirm)
    else -> listOf(R.string.chat_info_incoming_unchecked)
}

/** Neutral note (what not to assume); never Warning or Error colours. */
@Composable
private fun InfoNote(text: String) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(NexaIcons.Info, contentDescription = null, tint = colors.onSurfaceMuted, size = 20.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
    }
}
