// BatteryImpactIndicator - Shape-coded estimate of the mesh's battery impact (hollow/half/filled).
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** How much of the impact dot is filled: Low 0 (hollow), Moderate 0.5 (half), High 1 (filled). */
fun impactFillFraction(impact: BatteryImpact): Float = when (impact) {
    BatteryImpact.Low -> 0f
    BatteryImpact.Moderate -> 0.5f
    BatteryImpact.High -> 1f
}

/** Low: muted. Moderate: OnSurface. High: Warning. The shape carries the meaning too. */
fun impactColor(impact: BatteryImpact, colors: NexaColors): Color = when (impact) {
    BatteryImpact.Low -> colors.onSurfaceMuted
    BatteryImpact.Moderate -> colors.onSurface
    BatteryImpact.High -> colors.warning
}

/** Spoken description; always says "estimated". */
@StringRes
fun impactDescriptionRes(impact: BatteryImpact): Int = when (impact) {
    BatteryImpact.Low -> R.string.status_impact_low
    BatteryImpact.Moderate -> R.string.status_impact_moderate
    BatteryImpact.High -> R.string.status_impact_high
}

/**
 * Estimated battery impact of keeping the mesh running, shape-coded so it never relies on
 * colour alone: a hollow muted ring (Low), a half-filled OnSurface ring (Moderate) or a filled
 * Warning dot (High). Described as "Estimated battery impact ...".
 */
@Composable
fun BatteryImpactIndicator(
    impact: BatteryImpact,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    val color = impactColor(impact, NexaTheme.colors)
    val fraction = impactFillFraction(impact)
    val description = stringResource(impactDescriptionRes(impact))
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        val strokePx = 1.5.dp.toPx()
        val radius = (this.size.minDimension - strokePx) / 2
        drawCircle(color = color, radius = radius, style = Stroke(strokePx))
        when {
            fraction >= 1f -> drawCircle(color = color, radius = radius)
            fraction > 0f -> {
                // Fill the bottom half (shape, not colour, carries "moderate").
                val diameter = radius * 2
                val topLeft = Offset(center.x - radius, center.y - radius)
                drawArc(
                    color = color,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = topLeft,
                    size = Size(diameter, diameter),
                )
            }
        }
    }
}

@NexaPreviews
@Composable
private fun BatteryImpactIndicatorPreview() {
    NexaPreviewMatrix {
        Row {
            BatteryImpact.entries.forEach { BatteryImpactIndicator(it, size = 24.dp) }
        }
    }
}
