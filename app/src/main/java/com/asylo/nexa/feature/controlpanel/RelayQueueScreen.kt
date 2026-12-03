// RelayQueueScreen - Stateless relay queue: own bundles with relay-window rings, carried count.
package com.asylo.nexa.feature.controlpanel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaSpinner
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.component.ephemeral.EphemeralText
import com.asylo.nexa.core.designsystem.component.ephemeral.TtlIndicator
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryCaption
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryCaptionColor
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryGlyph
import com.asylo.nexa.core.designsystem.component.ephemeral.deliveryTint
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.core.ui.rememberNow
import com.asylo.nexa.feature.networking.PeerLabelUi

/** Test tag on the relay queue screen root. */
const val RELAY_QUEUE_SCREEN_TAG = "relay_queue_screen"

/**
 * Relay queue (blueprint 5.14). [now] ticks every minute; the ring and the decaying caption read
 * it in the draw phase. Ring progress = (now - createdAt) / relay window, never the store's
 * sliding expiry. EphemeralText is only used while the window is open (the ring repeats it).
 */
@Composable
fun RelayQueueScreen(
    state: RelayQueueUiState,
    onBack: () -> Unit,
    onOpenChat: (deviceId: String) -> Unit,
    modifier: Modifier = Modifier,
    now: State<Long> = rememberNow(),
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(modifier = modifier.fillMaxSize().testTag(RELAY_QUEUE_SCREEN_TAG)) {
        NexaTopBar(title = stringResource(R.string.relay_title), onNavigate = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset + 24.dp)) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.relay_intro),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NexaTheme.colors.onSurfaceMuted,
                )
            }
            when {
                state.isLoading -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        NexaSpinner(size = 24.dp, color = NexaTheme.colors.primary)
                    }
                }
                state.isEmpty -> item(key = "empty") {
                    EmptyState(
                        icon = NexaIcons.Schedule,
                        title = stringResource(R.string.relay_empty_title),
                        modifier = Modifier.fillMaxWidth(),
                        body = stringResource(R.string.relay_empty_body),
                    )
                }
                else -> {
                    item(key = "own_header") { SectionHeader(stringResource(R.string.relay_section_yours)) }
                    if (state.own.isEmpty()) {
                        item(key = "own_empty") {
                            Text(
                                text = stringResource(R.string.relay_own_empty),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NexaTheme.colors.onSurfaceMuted,
                            )
                        }
                    } else {
                        items(state.own, key = { it.bundleId }) { bundle ->
                            QueuedBundleRow(bundle, now, onClick = { onOpenChat(bundle.destinationId) })
                        }
                    }
                    item(key = "others_header") { SectionHeader(stringResource(R.string.relay_section_others)) }
                    item(key = "others") { CarryingCard(state.carryingForOthers) }
                }
            }
        }
    }
}

@Composable
private fun QueuedBundleRow(bundle: QueuedBundleUi, now: State<Long>, onClick: () -> Unit) {
    val colors = NexaTheme.colors
    val nowMillis = now.value
    val consumed = remember(bundle.createdAt, bundle.windowEndsAt, now) {
        { RelayQueueMapper.consumed(bundle.createdAt, bundle.windowEndsAt, now.value) }
    }
    val minutes = RelayQueueMapper.minutesLeft(bundle.windowEndsAt, nowMillis)
    val windowOpen = RelayQueueMapper.isWindowOpen(bundle, nowMillis)
    val remaining = pluralStringResource(R.plurals.common_minutes_left, minutes, minutes)
    val to = bundle.to.title.asString()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .clickable(onClickLabel = stringResource(R.string.relay_open_chat), role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TtlIndicator(consumed = consumed, remainingLabel = remaining, size = 32.dp) {
            deliveryGlyph(bundle.state, reducedMotion = true)?.let { glyph ->
                NexaIcon(glyph, contentDescription = null, tint = deliveryTint(bundle.state, onContainer = false, colors), size = 16.dp)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.relay_to, to),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (windowOpen) {
                // Only Queued bundles are retried by this phone; a Forwarded one sits with relays and
                // its delivery can never be confirmed, so its caption says so.
                val caption = when (bundle.state) {
                    DeliveryIndicator.Forwarded -> stringResource(R.string.relay_caption_forwarded, remaining)
                    else -> stringResource(R.string.relay_caption_queued, remaining)
                }
                EphemeralText(text = caption, consumed = consumed, style = MaterialTheme.typography.labelMedium)
            } else {
                Text(
                    text = if (bundle.state == DeliveryIndicator.Queued) {
                        stringResource(R.string.relay_caption_window_closed)
                    } else {
                        // Forwarded after the window: "Forwarded · delivery not confirmed" (it may still arrive).
                        deliveryCaption(bundle.state, retrying = false)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = deliveryCaptionColor(bundle.state, colors),
                )
            }
            Text(
                text = if (bundle.attemptedPeerCount > 0) {
                    pluralStringResource(R.plurals.relay_tried, bundle.attemptedPeerCount, bundle.attemptedPeerCount)
                } else {
                    stringResource(R.string.relay_not_tried)
                },
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceMuted,
            )
        }
    }
}

@Composable
private fun CarryingCard(count: Int) {
    NexaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = pluralStringResource(R.plurals.relay_carrying_count, count, count),
            style = MaterialTheme.typography.titleMedium,
            color = NexaTheme.colors.onSurface,
        )
        Text(
            text = stringResource(R.string.relay_carrying_note),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = NexaTheme.colors.onSurfaceMuted,
        )
    }
}

@NexaPreviews
@Composable
private fun RelayQueueScreenPreview() {
    val now = 1_700_000_000_000L
    val label = PeerLabelUi(UiText.Raw("Thandi"), false, UiText.Raw("A1B2 C3D4 E5F6 0718"), true, null, false, null)
    fun bundle(id: String, state: DeliveryIndicator, ageMin: Long) = QueuedBundleUi(
        bundleId = id,
        destinationId = "d1",
        to = label,
        state = state,
        createdAt = now - ageMin * 60_000L,
        windowEndsAt = now - ageMin * 60_000L + 3_600_000L,
        attemptedPeerCount = 2,
    )
    NexaPreviewMatrix {
        RelayQueueScreen(
            state = RelayQueueUiState(
                isLoading = false,
                own = listOf(
                    bundle("a", DeliveryIndicator.Queued, 18),
                    bundle("b", DeliveryIndicator.Forwarded, 40),
                    bundle("c", DeliveryIndicator.Queued, 55),
                    bundle("d", DeliveryIndicator.Expired, 61),
                ),
                carryingForOthers = 3,
            ),
            onBack = {},
            onOpenChat = {},
            modifier = Modifier.fillMaxWidth().height(640.dp),
            now = remember { mutableLongStateOf(now) },
        )
    }
}
