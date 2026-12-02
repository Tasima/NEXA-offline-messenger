// TtlIndicator - Canvas depletion ring for real relay windows, with a critical-phase pulse.
package com.asylo.nexa.core.designsystem.component.ephemeral

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import kotlin.math.roundToInt

/** Phase of a relay window by the fraction of it already consumed. */
enum class TtlPhase { Fresh, Aging, Critical, Expired }

/** Fresh below 0.5, Aging 0.5 to 0.8, Critical above 0.8, Expired at 1 or more. */
fun ttlPhaseOf(consumed: Float): TtlPhase = when {
    consumed.isNaN() -> TtlPhase.Fresh
    consumed >= 1f -> TtlPhase.Expired
    consumed > CRITICAL_FROM -> TtlPhase.Critical
    consumed >= AGING_FROM -> TtlPhase.Aging
    else -> TtlPhase.Fresh
}

internal const val AGING_FROM = 0.5f
internal const val CRITICAL_FROM = 0.8f

/**
 * Arc colour for [phase]. The critical arc always uses `ttlCriticalOnContainer` (#D08A8A):
 * `ttlCritical` (#A85C5C) is only 2.79:1 against the track and 2.70:1 inside a bubble (3.1).
 */
fun ttlArcColor(phase: TtlPhase, colors: NexaColors): Color = when (phase) {
    TtlPhase.Fresh -> colors.ttlFresh
    TtlPhase.Aging -> colors.ttlAging
    TtlPhase.Critical, TtlPhase.Expired -> colors.ttlCriticalOnContainer
}

/**
 * Depleting ring for a real relay window. **Bind only to real expiries** (your own queued
 * bundles); NEXA messages never self-destruct.
 *
 * - The arc shows the remaining fraction, starting at 12 o'clock.
 * - A track is drawn on plain surfaces; inside bubbles ([onContainer]) there is no track.
 * - Critical pulse: stroke 2->3dp and alpha 1->0.7 over 800ms, reversing; static when
 *   Reduce motion is on.
 * - Semantics: `progressBarRangeInfo` (consumed, rounded to 1%) and `stateDescription` =
 *   [remainingLabel] (e.g. "42 minutes left", formatted by the caller at minute granularity).
 *
 * @param content optional centred glyph (Queued draws a 14dp `schedule` inside a 20dp ring).
 */
@Composable
fun TtlIndicator(
    consumed: () -> Float,
    remainingLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    stroke: Dp = 2.dp,
    onContainer: Boolean = false,
    content: (@Composable () -> Unit)? = null,
) {
    val colors = NexaTheme.colors
    val motion = NexaTheme.motion
    val phase by remember(consumed) { derivedStateOf { ttlPhaseOf(consumed()) } }
    val percent by remember(consumed) {
        derivedStateOf { (consumed().coerceIn(0f, 1f) * 100).roundToInt() / 100f }
    }
    val pulse: State<Float> = if (phase == TtlPhase.Critical && !motion.reduced) {
        rememberInfiniteTransition(label = "ttlCritical").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(motion.criticalPulseMs), RepeatMode.Reverse),
            label = "ttlPulse",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val track = colors.outlineVariant
    Box(
        modifier = modifier
            .size(size)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(percent, 0f..1f)
                stateDescription = remainingLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = pulse.value
            val strokePx = (stroke + 1.dp * p).toPx()
            val alpha = 1f - 0.3f * p
            val inset = strokePx / 2
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            if (!onContainer) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke.toPx()))
            }
            val remaining = 1f - consumed().coerceIn(0f, 1f)
            drawArc(
                color = ttlArcColor(ttlPhaseOf(consumed()), colors),
                startAngle = -90f,
                sweepAngle = 360f * remaining,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                alpha = alpha,
                style = Stroke(strokePx, cap = StrokeCap.Round),
            )
        }
        content?.invoke()
    }
}

@NexaPreviews
@Composable
private fun TtlIndicatorPreview() {
    NexaPreviewMatrix {
        Row {
            listOf(0.1f, 0.6f, 0.9f, 1f).forEach { c ->
                TtlIndicator(
                    consumed = { c },
                    remainingLabel = pluralStringResource(R.plurals.common_minutes_left, 42, 42),
                    size = 32.dp,
                )
            }
        }
    }
}
