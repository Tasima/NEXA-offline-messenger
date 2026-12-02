// NexaPreviews - Multipreview annotation and preview scaffolding for design-system components.
package com.asylo.nexa.core.designsystem.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme

private const val PREVIEW_BG = 0xFF0A0A0CL

/**
 * NEXA multipreview: Pixel 7, font scale 1.5 and 2.0, and Arabic (RTL). Combine with
 * [NexaPreviewMatrix], which renders both identity modes with Reduce motion on.
 */
@Preview(name = "Pixel 7", device = Devices.PIXEL_7, showBackground = true, backgroundColor = PREVIEW_BG)
@Preview(name = "Font 1.5", fontScale = 1.5f, showBackground = true, backgroundColor = PREVIEW_BG)
@Preview(name = "Font 2.0", fontScale = 2.0f, showBackground = true, backgroundColor = PREVIEW_BG)
@Preview(name = "RTL ar", locale = "ar", showBackground = true, backgroundColor = PREVIEW_BG)
annotation class NexaPreviews

/**
 * Renders [content] once per identity mode (Standard, then Ghost) inside [NexaTheme] with
 * `reducedMotion = true`, so previews are static and show both accents.
 */
@Composable
fun NexaPreviewMatrix(content: @Composable ColumnScope.() -> Unit) {
    Column {
        NexaIdentityMode.entries.forEach { mode ->
            NexaTheme(identityMode = mode, reducedMotion = true) {
                Surface(color = NexaTheme.colors.background) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}
