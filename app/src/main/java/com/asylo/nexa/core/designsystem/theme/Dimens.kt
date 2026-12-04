// Dimens - NEXA spacing, sizes and touch targets (docs/DESIGN_SYSTEM.md, "Dimensions").
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NexaDimens(
    val spaceXxs: Dp = 2.dp,
    val spaceXs: Dp = 4.dp,
    val spaceS: Dp = 8.dp,
    val spaceM: Dp = 12.dp,
    val spaceL: Dp = 16.dp,
    val spaceXl: Dp = 24.dp,
    val spaceXxl: Dp = 32.dp,
    /** Global status bar minimum height; grows to [minTouch] at font scale >= 1.3. */
    val statusBarMinHeight: Dp = 40.dp,
    /** Primary / Secondary / Danger button height. */
    val buttonHeight: Dp = 52.dp,
    /** Text button visual height; its touch target is [minTouch]. */
    val textButtonHeight: Dp = 44.dp,
    val minTouch: Dp = 48.dp,
    val iconSmall: Dp = 16.dp,
    val iconMedium: Dp = 20.dp,
    val iconLarge: Dp = 24.dp,
    val avatarSmall: Dp = 40.dp,
    val avatarLarge: Dp = 64.dp,
    val ttlRing: Dp = 20.dp,
    /** Focus ring width (2dp Primary border). */
    val focusRing: Dp = 2.dp,
)

val DefaultNexaDimens = NexaDimens()

val LocalNexaDimens = staticCompositionLocalOf { DefaultNexaDimens }
