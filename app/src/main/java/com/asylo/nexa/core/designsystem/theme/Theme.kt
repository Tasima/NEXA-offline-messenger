// Theme - NexaTheme: fixed dark Material 3 Expressive theme with Standard / Ghost accents.
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

/** Which identity the signed-in (or onboarding) user has; only the accent changes. */
enum class NexaIdentityMode { Standard, Ghost }

/**
 * Root theme for every Compose screen.
 *
 * Provides [LocalNexaColors] (Standard or Ghost), [LocalNexaTextStyles], [LocalNexaMotion] and
 * [LocalNexaDimens], then wraps [MaterialExpressiveTheme] with the fixed [NexaDarkColorScheme]
 * (dynamic colour is never used) and either [MotionScheme.standard] or [ReducedMotionScheme].
 *
 * @param reducedMotion pass the resolved app preference, e.g. `rememberReducedMotion(pref)`.
 */
@Composable
fun NexaTheme(
    identityMode: NexaIdentityMode = NexaIdentityMode.Standard,
    reducedMotion: Boolean = rememberReducedMotion(),
    content: @Composable () -> Unit,
) {
    val colors = when (identityMode) {
        NexaIdentityMode.Standard -> StandardNexaColors
        NexaIdentityMode.Ghost -> GhostNexaColors
    }
    val motion = remember(reducedMotion) { NexaMotion(reduced = reducedMotion) }
    CompositionLocalProvider(
        LocalNexaColors provides colors,
        LocalNexaTextStyles provides DefaultNexaTextStyles,
        LocalNexaMotion provides motion,
        LocalNexaDimens provides DefaultNexaDimens,
    ) {
        MaterialExpressiveTheme(
            colorScheme = NexaDarkColorScheme,
            motionScheme = if (reducedMotion) ReducedMotionScheme else MotionScheme.standard(),
            shapes = NexaShapes,
            typography = NexaTypography,
            content = content,
        )
    }
}

/** Accessors for the NEXA-specific theme values. */
object NexaTheme {
    val colors: NexaColors
        @Composable @ReadOnlyComposable get() = LocalNexaColors.current

    val textStyles: NexaTextStyles
        @Composable @ReadOnlyComposable get() = LocalNexaTextStyles.current

    val motion: NexaMotion
        @Composable @ReadOnlyComposable get() = LocalNexaMotion.current

    val dimens: NexaDimens
        @Composable @ReadOnlyComposable get() = LocalNexaDimens.current
}
