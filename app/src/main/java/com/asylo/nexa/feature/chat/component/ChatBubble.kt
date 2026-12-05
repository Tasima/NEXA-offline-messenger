// ChatBubble - Message bubble (outgoing right on PrimaryContainer, incoming left), footer, menu, day header.
package com.asylo.nexa.feature.chat.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryStatusLabel
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryCaption
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaBubbleShapes
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.feature.chat.ChatItem
import com.asylo.nexa.core.ui.messaging.MessagingUiMapper
import com.asylo.nexa.core.ui.messaging.dayHeaderLabel
import com.asylo.nexa.core.ui.messaging.formatClockTime
import com.asylo.nexa.core.ui.messaging.reasonRes

/** Width cap of a bubble relative to the list. */
private const val BUBBLE_MAX_WIDTH_FRACTION = 0.8f

/** Delivery caption pieces for a bubble at [nowMillis] (shared with the Message info sheet). */
internal data class DeliveryUi(
    val state: DeliveryIndicator,
    val retrying: Boolean,
    val timeLeft: String?,
    val failureReason: String?,
    val consumed: (() -> Float)?,
)

@Composable
internal fun deliveryUiOf(bubble: ChatItem.Bubble, nowMillis: Long): DeliveryUi? {
    val state = bubble.delivery ?: return null
    val relayEnds = bubble.relayEndsAt
    // The ring and "time left" exist only for a queued message inside its real 1h window.
    val openWindowEnd = relayEnds?.takeIf { state == DeliveryIndicator.Queued && it > nowMillis }
    val timeLeft = if (openWindowEnd != null) {
        val minutes = MessagingUiMapper.minutesLeft(openWindowEnd, nowMillis)
        pluralStringResource(R.plurals.common_minutes_left, minutes, minutes)
    } else {
        null
    }
    val consumed: (() -> Float)? = openWindowEnd?.let { end ->
        { MessagingUiMapper.relayConsumed(bubble.timeMillis, end, nowMillis) }
    }
    return DeliveryUi(
        state = state,
        retrying = MessagingUiMapper.isRetrying(relayEnds, nowMillis),
        timeLeft = timeLeft,
        failureReason = bubble.failure?.let { stringResource(it.reasonRes()) },
        consumed = consumed,
    )
}

/**
 * One message. Outgoing bubbles sit at the end on PrimaryContainer, incoming at the start on
 * SurfaceElevated (both RTL-aware), at most 80% wide. The whole bubble (text + footer, at least
 * 48dp tall) opens Message info; long-press opens Copy / Retry / Info. TalkBack reads one merged
 * sentence ("You, 14:03: …. Queued · retrying, 42 minutes left") with the same custom actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatBubble(
    bubble: ChatItem.Bubble,
    peerName: String,
    nowMillis: Long,
    onInfo: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val context = LocalContext.current
    val outgoing = bubble.outgoing
    val shape = if (outgoing) NexaBubbleShapes.Outgoing else NexaBubbleShapes.Incoming
    val alignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart
    val time = remember(bubble.timeMillis) { formatClockTime(context, bubble.timeMillis) }
    val body = bubble.text ?: stringResource(R.string.chat_unsupported_message)
    val delivery = deliveryUiOf(bubble, nowMillis)
    val caption = delivery?.let { deliveryCaption(it.state, it.retrying, it.timeLeft, it.failureReason) }
    val spoken = if (outgoing) {
        stringResource(R.string.chat_bubble_spoken_outgoing, time, body, caption.orEmpty())
    } else {
        stringResource(R.string.chat_bubble_spoken_incoming, peerName, time, body)
    }
    val infoLabel = stringResource(R.string.chat_info)
    val copyLabel = stringResource(R.string.chat_copy)
    val retryLabel = stringResource(R.string.chat_retry)
    val moreLabel = stringResource(R.string.chat_more_actions)
    var menuOpen by rememberSaveable(bubble.key) { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = alignment) {
        Box(modifier = Modifier.fillMaxWidth(BUBBLE_MAX_WIDTH_FRACTION), contentAlignment = alignment) {
            Column(
                modifier = Modifier
                    .clip(shape)
                    .background(if (outgoing) colors.bubbleOutgoing else colors.bubbleIncoming)
                    .nexaFocusRing(shape)
                    .combinedClickable(
                        onClickLabel = infoLabel,
                        onLongClickLabel = moreLabel,
                        onLongClick = { menuOpen = true },
                        onClick = onInfo,
                    )
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        customActions = buildList {
                            if (bubble.text != null) add(CustomAccessibilityAction(copyLabel) { onCopy(); true })
                            if (bubble.canRetry) add(CustomAccessibilityAction(retryLabel) { onRetry(); true })
                            add(CustomAccessibilityAction(infoLabel) { onInfo(); true })
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (bubble.text != null) colors.onSurface else colors.onSurfaceMuted,
                )
                BubbleFooter(time = time, delivery = delivery, modifier = Modifier.align(Alignment.End))
                if (bubble.canRetry) {
                    NexaButton(
                        text = retryLabel,
                        onClick = onRetry,
                        variant = NexaButtonVariant.Text,
                        leadingIcon = NexaIcons.Refresh,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
            BubbleMenu(
                expanded = menuOpen,
                canCopy = bubble.text != null,
                canRetry = bubble.canRetry,
                onDismiss = { menuOpen = false },
                onCopy = { menuOpen = false; onCopy() },
                onRetry = { menuOpen = false; onRetry() },
                onInfo = { menuOpen = false; onInfo() },
            )
        }
    }
}

@Composable
private fun BubbleFooter(time: String, delivery: DeliveryUi?, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
        if (delivery != null) {
            DeliveryStatusLabel(
                state = delivery.state,
                retrying = delivery.retrying,
                onContainer = true,
                timeLeft = delivery.timeLeft,
                failureReason = delivery.failureReason,
                ttlConsumed = delivery.consumed,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun BubbleMenu(
    expanded: Boolean,
    canCopy: Boolean,
    canRetry: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onInfo: () -> Unit,
) {
    val colors = NexaTheme.colors
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = colors.surfaceOverlay) {
        if (canCopy) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_copy)) },
                onClick = onCopy,
                leadingIcon = { NexaIcon(NexaIcons.ContentCopy, contentDescription = null) },
            )
        }
        if (canRetry) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_retry)) },
                onClick = onRetry,
                leadingIcon = { NexaIcon(NexaIcons.Refresh, contentDescription = null) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_info)) },
            onClick = onInfo,
            leadingIcon = { NexaIcon(NexaIcons.Info, contentDescription = null) },
        )
    }
}

/** "Today" / "Yesterday" / date, centred, exposed as a heading for TalkBack navigation. */
@Composable
internal fun DayHeader(dayMillis: Long, nowMillis: Long, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Box(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            text = dayHeaderLabel(dayMillis, nowMillis),
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(colors.surfaceElevated)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
        )
    }
}
