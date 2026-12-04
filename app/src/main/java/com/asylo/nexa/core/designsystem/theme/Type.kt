// Type - NEXA typography (docs/DESIGN_SYSTEM.md, "Typography") and the monospace fingerprint styles.
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

/**
 * Spec styles are kept exactly: headlineMedium 20/28 Medium, titleMedium 14/20 SemiBold,
 * bodyLarge 15/22, bodyMedium 14/20, labelSmall 10/14 Medium +0.4sp (non-essential metadata only).
 * labelMedium 12/16 Medium carries essential captions (Not sent, time left, nav labels).
 */
val NexaTypography = Typography(
    displayLarge = style(32, 40, FontWeight.Normal),
    displayMedium = style(28, 36, FontWeight.Normal),
    displaySmall = style(24, 32, FontWeight.Normal),
    headlineLarge = style(24, 32, FontWeight.Medium),
    headlineMedium = style(20, 28, FontWeight.Medium),
    headlineSmall = style(18, 24, FontWeight.Medium),
    titleLarge = style(18, 24, FontWeight.SemiBold),
    titleMedium = style(14, 20, FontWeight.SemiBold),
    titleSmall = style(13, 18, FontWeight.SemiBold),
    bodyLarge = style(15, 22, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(10, 14, FontWeight.Medium, tracking = 0.4),
)

/**
 * Monospace styles for fingerprints. [mono] (13sp) is the minimum size for comparing keys.
 */
@Immutable
data class NexaTextStyles(
    val mono: TextStyle,
    val monoSubtitle: TextStyle,
    val monoVerify: TextStyle,
)

val DefaultNexaTextStyles = NexaTextStyles(
    mono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
    ),
    monoSubtitle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
    monoVerify = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.5.sp,
    ),
)

val LocalNexaTextStyles = staticCompositionLocalOf { DefaultNexaTextStyles }
