// FocusRing - The 2dp Primary keyboard-focus border for clickable cards, rows and bars.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.theme.LocalNexaColors
import com.asylo.nexa.core.designsystem.theme.LocalNexaDimens

/**
 * Draws a 2dp focus-colour border while the following focusable (for example a `clickable`)
 * has focus. Place it before the clickable modifier.
 */
fun Modifier.nexaFocusRing(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val color = LocalNexaColors.current.focus
    val width = LocalNexaDimens.current.focusRing
    this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .border(width, if (focused) color else Color.Transparent, shape)
}
