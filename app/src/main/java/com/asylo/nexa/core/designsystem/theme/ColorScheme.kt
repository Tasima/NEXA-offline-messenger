// ColorScheme - The fixed Material 3 dark colour scheme (never dynamic).
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme

/**
 * Fixed M3 mapping of the NEXA tokens (docs/DESIGN_SYSTEM.md, "Colour scheme").
 * Dynamic colour is never used.
 *
 * - M3 `surface` / `background` = [NexaPalette.Black]; the spec "Surface" is `surfaceContainer`.
 * - `surfaceTint` = Black, so elevated M3 surfaces get no tonal tint.
 * - Fixed roles reuse the same values as their non-fixed counterparts.
 */
val NexaDarkColorScheme: ColorScheme = darkColorScheme(
    primary = NexaPalette.Primary,
    onPrimary = NexaPalette.OnPrimary,
    primaryContainer = NexaPalette.PrimaryContainer,
    onPrimaryContainer = NexaPalette.OnSurface,
    inversePrimary = NexaPalette.InversePrimary,
    secondary = NexaPalette.Secondary,
    onSecondary = NexaPalette.Black,
    secondaryContainer = NexaPalette.SecondaryContainer,
    onSecondaryContainer = NexaPalette.OnSurface,
    tertiary = NexaPalette.GhostViolet,
    onTertiary = NexaPalette.Black,
    tertiaryContainer = NexaPalette.GhostVioletContainer,
    onTertiaryContainer = NexaPalette.OnSurface,
    background = NexaPalette.Black,
    onBackground = NexaPalette.OnSurface,
    surface = NexaPalette.Black,
    onSurface = NexaPalette.OnSurface,
    surfaceVariant = NexaPalette.SurfaceElevated,
    onSurfaceVariant = NexaPalette.OnSurfaceMuted,
    surfaceTint = NexaPalette.Black,
    inverseSurface = NexaPalette.OnSurface,
    inverseOnSurface = NexaPalette.Surface,
    error = NexaPalette.Error,
    onError = NexaPalette.OnError,
    errorContainer = NexaPalette.ErrorContainer,
    onErrorContainer = NexaPalette.OnErrorContainer,
    outline = NexaPalette.Outline,
    outlineVariant = NexaPalette.OutlineVariant,
    scrim = NexaPalette.Scrim,
    surfaceBright = NexaPalette.SurfaceOverlay,
    surfaceDim = NexaPalette.Black,
    surfaceContainer = NexaPalette.Surface,
    surfaceContainerHigh = NexaPalette.SurfaceElevated,
    surfaceContainerHighest = NexaPalette.SurfaceOverlay,
    surfaceContainerLow = NexaPalette.SurfaceContainerLow,
    surfaceContainerLowest = NexaPalette.Black,
    primaryFixed = NexaPalette.Primary,
    primaryFixedDim = NexaPalette.Primary,
    onPrimaryFixed = NexaPalette.OnPrimary,
    onPrimaryFixedVariant = NexaPalette.OnPrimary,
    secondaryFixed = NexaPalette.Secondary,
    secondaryFixedDim = NexaPalette.Secondary,
    onSecondaryFixed = NexaPalette.Black,
    onSecondaryFixedVariant = NexaPalette.Black,
    tertiaryFixed = NexaPalette.GhostViolet,
    tertiaryFixedDim = NexaPalette.GhostViolet,
    onTertiaryFixed = NexaPalette.Black,
    onTertiaryFixedVariant = NexaPalette.Black,
)
