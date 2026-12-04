// Shape - NEXA corner radii and RTL-aware message bubble shapes (docs/DESIGN_SYSTEM.md, "Shapes").
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** small 8 (Text button), medium 12 (buttons, cards), extraLarge 20 (dialogs). */
val NexaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/**
 * Bubble shapes. `RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)` is
 * start/end based, so the tail corner flips automatically in RTL.
 */
object NexaBubbleShapes {
    /** Outgoing (own) bubble: tail at the bottom end. */
    val Outgoing = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomEnd = 4.dp,
        bottomStart = 16.dp,
    )

    /** Incoming bubble: tail at the bottom start. */
    val Incoming = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomEnd = 16.dp,
        bottomStart = 4.dp,
    )
}
