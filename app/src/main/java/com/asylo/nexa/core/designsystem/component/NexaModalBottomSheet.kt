// NexaModalBottomSheet - ModalBottomSheet with the visible SurfaceElevated container.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Bottom sheet for NEXA. Always uses SurfaceElevated: the M3 default (`surfaceContainerLow`)
 * is 1.03:1 against Black and effectively invisible. Back and scrim taps dismiss.
 *
 * `ModalBottomSheet` is still `@ExperimentalMaterial3Api` in material3 1.5, so callers that
 * pass their own [sheetState] opt in too.
 */
@ExperimentalMaterial3Api
@Composable
fun NexaModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberBottomSheetState(
        SheetValue.Hidden,
        setOf(SheetValue.Hidden, SheetValue.Expanded),
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NexaTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) },
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@NexaPreviews
@Composable
private fun NexaModalBottomSheetPreview() {
    NexaPreviewMatrix {
        NexaModalBottomSheet(onDismissRequest = {}) {
            Text("Relay window", modifier = Modifier.padding(16.dp))
        }
    }
}
