// Color - Raw NEXA colour tokens (docs/DESIGN_SYSTEM.md, "Colour").
// Use NexaColors / NexaTheme.colors in UI code.
package com.asylo.nexa.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Every colour token of the NEXA palette, exactly as listed in docs/DESIGN_SYSTEM.md ("Palette").
 *
 * Naming trap: the spec token **Surface** (`#121215`) is Material 3 `surfaceContainer`;
 * Material 3 `surface` is [Black]. See [NexaDarkColorScheme] for the role mapping.
 *
 * Contrast notes (WCAG, against [Black] unless noted) are asserted by `ContrastTest`.
 */
object NexaPalette {
    /** App background; M3 `background` / `surface`. */
    val Black = Color(0xFF0A0A0C)

    /** Status bar, nav bar, sticky composer; M3 `surfaceContainer`. */
    val Surface = Color(0xFF121215)

    /** Cards, incoming bubble, bottom sheets; M3 `surfaceContainerHigh` / `surfaceVariant`. */
    val SurfaceElevated = Color(0xFF1A1A1E)

    /** Dialogs, menus, snackbar, critical card; M3 `surfaceContainerHighest` / `surfaceBright`. */
    val SurfaceOverlay = Color(0xFF222226)

    /** M3 `surfaceContainerLow` (not a spec token; only used by M3 defaults). */
    val SurfaceContainerLow = Color(0xFF0F0F12)

    /** Interactive elements, focus ring, ttlFresh. 5.82:1 on Black. */
    val Primary = Color(0xFF7C8CA8)

    /** Label on Primary. A white label would only reach 3.40:1. */
    val OnPrimary = Color(0xFF0A0A0C)

    /** Outgoing bubble. */
    val PrimaryContainer = Color(0xFF2A3140)
    val InversePrimary = Color(0xFF4A5874)

    val Secondary = Color(0xFF8A93A6)

    /** Navigation indicator. */
    val SecondaryContainer = Color(0xFF24282F)

    /** Standard accent: onboarding CTA, own-identity marker. 11.17:1 with a Black label. */
    val NeonBlue = Color(0xFF00D4FF)

    /** Standard identity chip. */
    val NeonBlueContainer = Color(0xFF08303A)

    /** Ghost accent; M3 `tertiary`. 7.00:1 with a Black label. */
    val GhostViolet = Color(0xFFA58CE0)

    /** Ghost chip; M3 `tertiaryContainer`. */
    val GhostVioletContainer = Color(0xFF2E2840)

    /** Delivered, connected, trusted, granted. */
    val Success = Color(0xFF5C9A6C)

    /** Queued, forwarded, low battery, power save, ttlAging. */
    val Warning = Color(0xFFB89C5C)

    /** Danger fill and error glyphs only. Never text (4.10:1 on Black, 2.70:1 in a bubble). */
    val Error = Color(0xFFA85C5C)

    /** Danger button label. */
    val OnError = Color(0xFFFFFFFF)

    /** Error text; in-bubble error and critical glyphs and arcs (= ttlCriticalOnContainer). */
    val ErrorText = Color(0xFFD08A8A)

    val ErrorContainer = Color(0xFF3A2222)
    val OnErrorContainer = Color(0xFFE8B4B4)

    /** Primary text. */
    val OnSurface = Color(0xFFE8E8EC)

    /** Secondary text. */
    val OnSurfaceMuted = Color(0xFF9898A0)

    /** Secondary button border, chip border, switch track outline. */
    val Outline = Color(0xFF74747E)

    /** Decorative dividers and ring track only. */
    val OutlineVariant = Color(0xFF2E2E34)

    val TtlFresh = Primary
    val TtlAging = Warning
    val TtlCritical = Error
    val TtlCriticalOnContainer = ErrorText

    /** Scrim colour; apply at [SCRIM_ALPHA]. */
    val Scrim = Color(0xFF000000)
    const val SCRIM_ALPHA = 0.6f
}
