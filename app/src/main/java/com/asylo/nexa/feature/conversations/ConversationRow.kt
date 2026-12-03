// ConversationRow - One Chats-tab row (identicon, title, fingerprint, preview, delivery, time) and its skeleton.
package com.asylo.nexa.feature.conversations

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.PresenceLabel
import com.asylo.nexa.core.designsystem.component.TrustChip
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryStateIcon
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryCaptionColor
import com.asylo.nexa.core.designsystem.component.fingerprintGroups
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.messaging.MessagingUiMapper
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.core.ui.messaging.formatListTimestamp
import com.asylo.nexa.core.ui.messaging.toPresenceState
import com.asylo.nexa.core.ui.rememberIdenticon

/**
 * A merged row node. Tap opens the chat; long-press and the "Peer details" custom action open
 * PeerDetail. There is deliberately no unread badge (NEXA stores no read state).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(
    row: ConversationRowUi,
    nowMillis: Long,
    onOpenChat: () -> Unit,
    onOpenPeer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val peerDetails = stringResource(R.string.conversations_peer_details)
    val openChat = stringResource(R.string.conversations_open_chat)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = openChat,
                onLongClickLabel = peerDetails,
                onLongClick = onOpenPeer,
                onClick = onOpenChat,
            )
            .semantics(mergeDescendants = true) {
                customActions = listOf(CustomAccessibilityAction(peerDetails) { onOpenPeer(); true })
            }
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val avatar = rememberIdenticon(row.fingerprintHex)
        PeerAvatar(
            seed = avatar.seed,
            modifier = avatar.modifier,
            presence = if (row.presence == PeerPresenceUi.Connected) true else null,
            ghost = row.isGhost,
            initials = row.title.take(1),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TitleLine(row, nowMillis)
            SubtitleLine(row.titleIsFingerprint, row.shortFingerprint, row.isGhost, row.presence, nowMillis)
            PreviewLine(row, nowMillis)
        }
    }
}

@Composable
private fun TitleLine(row: ConversationRowUi, nowMillis: Long) {
    val colors = NexaTheme.colors
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PeerTitle(row.title, row.titleIsFingerprint, Modifier.weight(1f, fill = false))
        if (row.trust != TrustLevel.Unverified) TrustChip(row.trust)
        Box(Modifier.weight(1f))
        Text(
            text = remember(row.timestampMillis, nowMillis) { formatListTimestamp(context, row.timestampMillis, nowMillis) },
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
            maxLines = 1,
        )
    }
}

/** Name in titleMedium, or a fingerprint title in mono that TalkBack reads group by group. */
@Composable
internal fun PeerTitle(title: String, titleIsFingerprint: Boolean, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    if (titleIsFingerprint) {
        val spoken = stringResource(
            R.string.identity_fingerprint_spoken,
            fingerprintSpoken(fingerprintGroups(title, FingerprintForm.Short)),
        )
        // The fingerprint is this peer's only identity: wrap between groups, never cut it off.
        Text(
            text = title,
            modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
            style = NexaTheme.textStyles.mono,
            color = colors.onSurface,
        )
    } else {
        Text(
            text = title,
            modifier = modifier,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Short fingerprint under a name; "Ghost" under a fingerprint title; "No key yet" without a key. */
@Composable
internal fun SubtitleLine(
    titleIsFingerprint: Boolean,
    shortFingerprint: String?,
    isGhost: Boolean,
    presence: PeerPresenceUi,
    nowMillis: Long,
) {
    val colors = NexaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            shortFingerprint != null -> {
                val spoken = stringResource(
                    R.string.identity_fingerprint_spoken,
                    fingerprintSpoken(fingerprintGroups(shortFingerprint, FingerprintForm.Short)),
                )
                Text(
                    text = shortFingerprint,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clearAndSetSemantics { contentDescription = spoken },
                    style = NexaTheme.textStyles.monoSubtitle,
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            titleIsFingerprint && isGhost -> MutedLabel(stringResource(R.string.conversations_ghost))
            !titleIsFingerprint -> MutedLabel(stringResource(R.string.conversations_no_key))
        }
        if (presence == PeerPresenceUi.Connected || presence == PeerPresenceUi.InRange) {
            presence.toPresenceState(nowMillis)?.let { PresenceLabel(it) }
        }
    }
}

@Composable
private fun MutedLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = NexaTheme.colors.onSurfaceMuted,
        maxLines = 1,
    )
}

/**
 * Preview, then the delivery glyph with a short visible caption ("Sent directly", never a bare
 * check that reads as "Delivered"). The preview ellipsizes first so the caption always shows.
 */
@Composable
private fun PreviewLine(row: ConversationRowUi, nowMillis: Long) {
    val colors = NexaTheme.colors
    val body = row.preview ?: stringResource(R.string.conversations_preview_unsupported)
    val text = if (row.previewOutgoing) stringResource(R.string.conversations_preview_you, body) else body
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = text,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val delivery = row.lastDelivery
        val caption = delivery?.let(::shortDeliveryCaptionRes)
        if (delivery != null && caption != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DeliveryStateIcon(
                    state = delivery,
                    retrying = MessagingUiMapper.isRetrying(row.lastRelayEndsAt, nowMillis),
                    contentDescription = null,
                )
                Text(
                    text = stringResource(caption),
                    style = MaterialTheme.typography.labelMedium,
                    color = deliveryCaptionColor(delivery, colors),
                    maxLines = 1,
                )
            }
        }
    }
}

/** One-word caption for a row; Unknown shows neither glyph nor caption. */
@StringRes
internal fun shortDeliveryCaptionRes(state: DeliveryIndicator): Int? = when (state) {
    DeliveryIndicator.Sending -> R.string.conversations_delivery_sending
    DeliveryIndicator.Queued -> R.string.conversations_delivery_queued
    DeliveryIndicator.Forwarded -> R.string.conversations_delivery_forwarded
    DeliveryIndicator.Delivered -> R.string.conversations_delivery_sent_directly
    DeliveryIndicator.Expired -> R.string.conversations_delivery_expired
    DeliveryIndicator.Failed -> R.string.conversations_delivery_not_sent
    DeliveryIndicator.Unknown -> null
}

/** Static placeholder row shown while loading takes longer than 300ms (no shimmer: motion-safe). */
@Composable
internal fun ConversationSkeletonRow(modifier: Modifier = Modifier) {
    val fill = NexaTheme.colors.surfaceElevated
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(fill, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(width = 140.dp, height = 14.dp).background(fill, RoundedCornerShape(4.dp)))
            Box(Modifier.size(width = 200.dp, height = 12.dp).background(fill, RoundedCornerShape(4.dp)))
        }
    }
}
