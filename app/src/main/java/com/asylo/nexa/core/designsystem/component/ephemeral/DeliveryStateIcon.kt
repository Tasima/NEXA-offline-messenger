// DeliveryStateIcon - Delivery glyph (pulse / rotate / spinner) and its always-paired caption.
package com.asylo.nexa.core.designsystem.component.ephemeral

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.component.NexaSpinner
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * The caption for [state] (docs/DESIGN_SYSTEM.md, "Time and delivery"): "Sending",
 * "Queued · retrying, 42m left", "Forwarded · ...", "Sent directly", "Expired · ...",
 * "Not sent · reason", "Status unavailable".
 */
@Composable
fun deliveryCaption(
    state: DeliveryIndicator,
    retrying: Boolean,
    timeLeft: String? = null,
    failureReason: String? = null,
): String {
    val res = deliveryCaptionRes(state, retrying, hasTimeLeft = timeLeft != null, hasReason = failureReason != null)
    return when {
        state == DeliveryIndicator.Queued && timeLeft != null -> stringResource(res, timeLeft)
        state == DeliveryIndicator.Failed && failureReason != null -> stringResource(res, failureReason)
        else -> stringResource(res)
    }
}

/**
 * Delivery glyph for an outgoing message (table in docs/DESIGN_SYSTEM.md, "Time and delivery").
 *
 * - Sending: 12dp indeterminate spinner (reduced motion: muted `schedule`).
 * - Queued: Warning `schedule`, alpha pulse 0.5 <-> 1.0 over 1000ms, reversing; drawn inside a
 *   [TtlIndicator] when [ttlConsumed] is given (bind only to the real relay window).
 * - Forwarded: Warning `sync`, rotating 360 degrees per 2000ms (linear, `rotationZ`) while
 *   [retrying]; static once the window has closed.
 * - Delivered: Success `done` ("Sent directly"). Expired: `timer_off`. Failed: `error`
 *   (`#D08A8A` inside a bubble, Error elsewhere). Unknown: no glyph.
 * - Every animation is static when Reduce motion is on; values are read in the draw phase.
 *
 * Always pair it with a caption ([DeliveryStatusLabel] does both). [contentDescription]
 * defaults to the caption; pass null when the caption is already visible next to it.
 */
@Composable
fun DeliveryStateIcon(
    state: DeliveryIndicator,
    retrying: Boolean,
    modifier: Modifier = Modifier,
    onContainer: Boolean = false,
    size: Dp = 14.dp,
    ttlConsumed: (() -> Float)? = null,
    timeLeft: String? = null,
    contentDescription: String? = deliveryCaption(state, retrying, timeLeft),
) {
    val colors = NexaTheme.colors
    val reduced = NexaTheme.motion.reduced
    val tint = deliveryTint(state, onContainer, colors)
    val semanticsModifier = if (contentDescription != null) {
        Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
    } else {
        Modifier.clearAndSetSemantics { }
    }
    val glyph = deliveryGlyph(state, reduced)
    val motionState = deliveryMotionValue(deliveryMotion(state, retrying, reduced))
    val outerSize = if (ttlConsumed != null && state == DeliveryIndicator.Queued) size + 6.dp else size
    Box(modifier = modifier.size(outerSize).then(semanticsModifier), contentAlignment = Alignment.Center) {
        when {
            state == DeliveryIndicator.Sending && glyph == null -> NexaSpinner(size = 12.dp, color = tint)
            glyph == null -> Unit
            else -> {
                val animated = Modifier.graphicsLayer {
                    when (deliveryMotion(state, retrying, reduced)) {
                        DeliveryMotion.Pulse -> alpha = motionState.value
                        DeliveryMotion.Rotate -> rotationZ = motionState.value
                        else -> Unit
                    }
                }
                val icon = @Composable { NexaIcon(glyph, contentDescription = null, modifier = animated, tint = tint, size = size) }
                if (ttlConsumed != null && state == DeliveryIndicator.Queued) {
                    TtlIndicator(
                        consumed = ttlConsumed,
                        remainingLabel = timeLeft.orEmpty(),
                        size = outerSize,
                        onContainer = onContainer,
                        content = icon,
                    )
                } else {
                    icon()
                }
            }
        }
    }
}

/** Infinite value for [motion]: pulse alpha, rotation degrees, or a constant when static. */
@Composable
private fun deliveryMotionValue(motion: DeliveryMotion): State<Float> {
    val durations = NexaTheme.motion
    return when (motion) {
        DeliveryMotion.Pulse -> rememberInfiniteTransition(label = "queuedPulse").animateFloat(
            initialValue = QUEUED_PULSE_MAX_ALPHA,
            targetValue = QUEUED_PULSE_MIN_ALPHA,
            animationSpec = infiniteRepeatable(tween(durations.pulseMs), RepeatMode.Reverse),
            label = "queuedAlpha",
        )
        DeliveryMotion.Rotate -> rememberInfiniteTransition(label = "forwardedRotation").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durations.rotationMs, easing = LinearEasing), RepeatMode.Restart),
            label = "forwardedDegrees",
        )
        DeliveryMotion.None, DeliveryMotion.Spinner -> remember { mutableFloatStateOf(1f) }
    }
}

/**
 * Glyph plus caption, read as one node ("Queued · retrying, 42m left"). Captions use
 * labelMedium (essential), muted, or ErrorText for Expired / Failed.
 */
@Composable
fun DeliveryStatusLabel(
    state: DeliveryIndicator,
    retrying: Boolean,
    modifier: Modifier = Modifier,
    onContainer: Boolean = false,
    timeLeft: String? = null,
    failureReason: String? = null,
    ttlConsumed: (() -> Float)? = null,
    style: TextStyle = MaterialTheme.typography.labelMedium,
) {
    val caption = deliveryCaption(state, retrying, timeLeft, failureReason)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DeliveryStateIcon(
            state = state,
            retrying = retrying,
            onContainer = onContainer,
            ttlConsumed = ttlConsumed,
            timeLeft = timeLeft,
            contentDescription = null,
        )
        Text(text = caption, style = style, color = deliveryCaptionColor(state, NexaTheme.colors))
    }
}

@NexaPreviews
@Composable
private fun DeliveryStateIconPreview() {
    NexaPreviewMatrix {
        DeliveryStatusLabel(DeliveryIndicator.Sending, retrying = false)
        DeliveryStatusLabel(DeliveryIndicator.Queued, retrying = true, timeLeft = "42m left", ttlConsumed = { 0.3f })
        DeliveryStatusLabel(DeliveryIndicator.Forwarded, retrying = true)
        DeliveryStatusLabel(DeliveryIndicator.Forwarded, retrying = false)
        DeliveryStatusLabel(DeliveryIndicator.Delivered, retrying = false)
        DeliveryStatusLabel(DeliveryIndicator.Expired, retrying = false, onContainer = true)
        DeliveryStatusLabel(DeliveryIndicator.Failed, retrying = false, failureReason = "peer not trusted")
        DeliveryStatusLabel(DeliveryIndicator.Unknown, retrying = false)
    }
}
