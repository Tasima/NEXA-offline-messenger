// NexaCard - Flat SurfaceElevated card; the critical variant adds elevation and an outline.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * NEXA card. Normal: SurfaceElevated, no elevation, 12dp corners. [critical]: SurfaceOverlay,
 * 4dp elevation and a 1dp OutlineVariant border (recorded deviation: shadows do not read on
 * black). Clickable cards get the 2dp focus ring.
 */
@Composable
fun NexaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    critical: Boolean = false,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NexaTheme.colors
    val shape = MaterialTheme.shapes.medium
    val cardColors = CardDefaults.cardColors(
        containerColor = if (critical) colors.surfaceOverlay else colors.surfaceElevated,
        contentColor = colors.onSurface,
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = if (critical) 4.dp else 0.dp)
    val border = if (critical) BorderStroke(1.dp, colors.outlineVariant) else null
    val body: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.padding(PaddingValues(contentPadding)), content = content)
    }
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.nexaFocusRing(shape),
            shape = shape,
            colors = cardColors,
            elevation = elevation,
            border = border,
            content = body,
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = cardColors,
            elevation = elevation,
            border = border,
            content = body,
        )
    }
}

@NexaPreviews
@Composable
private fun NexaCardPreview() {
    NexaPreviewMatrix {
        NexaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Relay window", style = MaterialTheme.typography.titleMedium)
            Text("Messages are retried for up to 1 hour.", color = NexaTheme.colors.onSurfaceMuted)
        }
        NexaCard(modifier = Modifier.fillMaxWidth(), critical = true, onClick = {}) {
            Text("Key changed", style = MaterialTheme.typography.titleMedium)
        }
    }
}
