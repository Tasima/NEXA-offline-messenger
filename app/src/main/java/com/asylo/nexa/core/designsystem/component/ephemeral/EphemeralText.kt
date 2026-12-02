// EphemeralText - Text that fades, blurs and reddens as a relay window runs out.
package com.asylo.nexa.core.designsystem.component.ephemeral

import android.os.Build
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

private const val DECAY_FROM = 0.5f
private const val COLOR_FROM = 0.8f
private const val MIN_ALPHA = 0.3f
private const val MAX_BLUR_DP = 4f

/** t = clamp((consumed - 0.5) / 0.5): 0 until half the window is used, 1 at the end. */
fun ephemeralProgress(consumed: Float): Float =
    if (consumed.isNaN()) 0f else ((consumed - DECAY_FROM) / (1f - DECAY_FROM)).coerceIn(0f, 1f)

/** Opacity 1.0 -> 0.3 over the second half of the window. */
fun ephemeralAlpha(consumed: Float): Float = 1f - (1f - MIN_ALPHA) * ephemeralProgress(consumed)

/** Blur radius in dp, 0 -> 4 over the second half of the window (applied on API 31+ only). */
fun ephemeralBlur(consumed: Float): Float = MAX_BLUR_DP * ephemeralProgress(consumed)

/** Fraction of the way from the base colour to ttlCritical: 0 until 80%, 1 at the end. */
fun ephemeralColorFraction(consumed: Float): Float =
    if (consumed.isNaN()) 0f else ((consumed - COLOR_FROM) / (1f - COLOR_FROM)).coerceIn(0f, 1f)

/**
 * Text that decays visually as [consumed] goes from 0.5 to 1: alpha 1 -> 0.3, blur 0 -> 4dp
 * (RenderEffect, API 31+), and colour -> ttlCritical in the last 20%. Below API 31 only alpha
 * and colour change (no scrim). Everything is applied in the draw phase, and the semantics
 * always carry the full [text].
 *
 * **Use only for RelayQueue captions whose value is duplicated elsewhere; never on message
 * bodies** (messages do not expire).
 */
@Composable
fun EphemeralText(
    text: String,
    consumed: () -> Float,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = NexaTheme.colors.onSurfaceMuted,
) {
    val critical = NexaTheme.colors.ttlCriticalOnContainer
    BasicText(
        text = text,
        modifier = modifier.graphicsLayer {
            val c = consumed()
            alpha = ephemeralAlpha(c)
            val blurPx = ephemeralBlur(c).dp.toPx()
            renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0f) {
                BlurEffect(blurPx, blurPx, TileMode.Decal)
            } else {
                null
            }
        },
        style = style,
        color = { lerp(color, critical, ephemeralColorFraction(consumed())) },
    )
}

@NexaPreviews
@Composable
private fun EphemeralTextPreview() {
    NexaPreviewMatrix {
        listOf(0.2f, 0.6f, 0.85f, 0.98f).forEach { c ->
            EphemeralText(text = "Bundle to 7F3A 91C2 · 12m left", consumed = { c })
        }
    }
}
