// NexaColors - Semantic colour set exposed through NexaTheme.colors (Standard and Ghost).
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic NEXA colours. Standard and Ghost differ only in [accent], [accentContainer] and
 * [isGhost]; primary and every state colour stay identical.
 *
 * [surface] here is the spec "Surface" token (M3 `surfaceContainer`), not M3 `surface`.
 */
@Immutable
data class NexaColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceOverlay: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val onError: Color,
    val errorText: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val outline: Color,
    val outlineVariant: Color,
    val ttlFresh: Color,
    val ttlAging: Color,
    val ttlCritical: Color,
    val ttlCriticalOnContainer: Color,
    val bubbleOutgoing: Color,
    val bubbleIncoming: Color,
    val focus: Color,
    val scrim: Color,
    val isGhost: Boolean,
)

/** Standard identity: NeonBlue accent. */
val StandardNexaColors = NexaColors(
    background = NexaPalette.Black,
    surface = NexaPalette.Surface,
    surfaceElevated = NexaPalette.SurfaceElevated,
    surfaceOverlay = NexaPalette.SurfaceOverlay,
    primary = NexaPalette.Primary,
    onPrimary = NexaPalette.OnPrimary,
    primaryContainer = NexaPalette.PrimaryContainer,
    onPrimaryContainer = NexaPalette.OnSurface,
    accent = NexaPalette.NeonBlue,
    onAccent = NexaPalette.Black,
    accentContainer = NexaPalette.NeonBlueContainer,
    success = NexaPalette.Success,
    warning = NexaPalette.Warning,
    error = NexaPalette.Error,
    onError = NexaPalette.OnError,
    errorText = NexaPalette.ErrorText,
    errorContainer = NexaPalette.ErrorContainer,
    onErrorContainer = NexaPalette.OnErrorContainer,
    onSurface = NexaPalette.OnSurface,
    onSurfaceMuted = NexaPalette.OnSurfaceMuted,
    outline = NexaPalette.Outline,
    outlineVariant = NexaPalette.OutlineVariant,
    ttlFresh = NexaPalette.TtlFresh,
    ttlAging = NexaPalette.TtlAging,
    ttlCritical = NexaPalette.TtlCritical,
    ttlCriticalOnContainer = NexaPalette.TtlCriticalOnContainer,
    bubbleOutgoing = NexaPalette.PrimaryContainer,
    bubbleIncoming = NexaPalette.SurfaceElevated,
    focus = NexaPalette.Primary,
    scrim = NexaPalette.Scrim.copy(alpha = NexaPalette.SCRIM_ALPHA),
    isGhost = false,
)

/** Ghost identity: Standard with the GhostViolet accent. */
val GhostNexaColors = StandardNexaColors.copy(
    accent = NexaPalette.GhostViolet,
    accentContainer = NexaPalette.GhostVioletContainer,
    isGhost = true,
)

val LocalNexaColors = staticCompositionLocalOf { StandardNexaColors }
