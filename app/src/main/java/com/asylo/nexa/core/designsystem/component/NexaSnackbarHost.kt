// NexaSnackbarHost - Snackbars on SurfaceOverlay with OnSurface text and a Primary action.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Replaces toasts across the Compose UI. */
@Composable
fun NexaSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data -> NexaSnackbar(data) }
}

@Composable
private fun NexaSnackbar(data: SnackbarData) {
    val colors = NexaTheme.colors
    Snackbar(
        snackbarData = data,
        shape = MaterialTheme.shapes.medium,
        containerColor = colors.surfaceOverlay,
        contentColor = colors.onSurface,
        actionColor = colors.primary,
        actionContentColor = colors.primary,
        dismissActionContentColor = colors.onSurfaceMuted,
    )
}

@NexaPreviews
@Composable
private fun NexaSnackbarPreview() {
    NexaPreviewMatrix {
        NexaSnackbar(
            object : SnackbarData {
                override val visuals = object : SnackbarVisuals {
                    override val message = "Trusted by you"
                    override val actionLabel = "Undo"
                    override val withDismissAction = false
                    override val duration = SnackbarDuration.Short
                }

                override fun performAction() = Unit
                override fun dismiss() = Unit
            },
        )
    }
}
