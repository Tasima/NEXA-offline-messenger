package com.asylo.nexa.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Black
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Error
import com.asylo.nexa.core.designsystem.theme.NexaPalette.ErrorContainer
import com.asylo.nexa.core.designsystem.theme.NexaPalette.ErrorText
import com.asylo.nexa.core.designsystem.theme.NexaPalette.GhostViolet
import com.asylo.nexa.core.designsystem.theme.NexaPalette.GhostVioletContainer
import com.asylo.nexa.core.designsystem.theme.NexaPalette.NeonBlue
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OnError
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OnErrorContainer
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OnPrimary
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OnSurface
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OnSurfaceMuted
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Outline
import com.asylo.nexa.core.designsystem.theme.NexaPalette.OutlineVariant
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Primary
import com.asylo.nexa.core.designsystem.theme.NexaPalette.PrimaryContainer
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Success
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Surface
import com.asylo.nexa.core.designsystem.theme.NexaPalette.SurfaceElevated
import com.asylo.nexa.core.designsystem.theme.NexaPalette.SurfaceOverlay
import com.asylo.nexa.core.designsystem.theme.NexaPalette.Warning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.x contrast ratios for every foreground/background token pair documented in
 * docs/DESIGN_SYSTEM.md ("Palette"). Body text must reach 4.5:1, UI components and icons 3:1.
 * Documented values are checked to two decimals so a token change cannot silently drift from
 * the spec.
 */
class ContrastTest {

    private data class TokenPair(
        val name: String,
        val fg: Color,
        val bg: Color,
        val documented: Double,
        val min: Double,
    )

    private val textPairs = listOf(
        TokenPair("OnSurface on Black", OnSurface, Black, 16.19, TEXT),
        TokenPair("OnSurface on Surface", OnSurface, Surface, 15.30, TEXT),
        TokenPair("OnSurface on SurfaceElevated", OnSurface, SurfaceElevated, 14.20, TEXT),
        TokenPair("OnSurface on SurfaceOverlay", OnSurface, SurfaceOverlay, 12.97, TEXT),
        TokenPair("OnSurface on PrimaryContainer (outgoing bubble)", OnSurface, PrimaryContainer, 10.66, TEXT),
        TokenPair("OnSurface on GhostVioletContainer", OnSurface, GhostVioletContainer, 11.50, TEXT),
        TokenPair("Muted on Black", OnSurfaceMuted, Black, 6.91, TEXT),
        TokenPair("Muted on SurfaceElevated", OnSurfaceMuted, SurfaceElevated, 6.06, TEXT),
        TokenPair("Muted on SurfaceOverlay", OnSurfaceMuted, SurfaceOverlay, 5.54, TEXT),
        TokenPair("Muted on PrimaryContainer", OnSurfaceMuted, PrimaryContainer, 4.55, TEXT),
        TokenPair("Primary on Black (Text button label)", Primary, Black, 5.82, TEXT),
        TokenPair("OnPrimary on Primary", OnPrimary, Primary, 5.82, TEXT),
        TokenPair("NeonBlue on Black", NeonBlue, Black, 11.17, TEXT),
        TokenPair("Black label on NeonBlue", Black, NeonBlue, 11.17, TEXT),
        TokenPair("GhostViolet on Black", GhostViolet, Black, 7.00, TEXT),
        TokenPair("Black label on GhostViolet", Black, GhostViolet, 7.00, TEXT),
        TokenPair("GhostViolet on SurfaceElevated", GhostViolet, SurfaceElevated, 6.14, TEXT),
        TokenPair("Success on Black", Success, Black, 5.93, TEXT),
        TokenPair("Black label on Success", Black, Success, 5.93, TEXT),
        TokenPair("Warning on Black", Warning, Black, 7.49, TEXT),
        TokenPair("Warning in bubble", Warning, PrimaryContainer, 4.93, TEXT),
        TokenPair("OnError label on Error", OnError, Error, 4.83, TEXT),
        TokenPair("ErrorText on Black", ErrorText, Black, 7.24, TEXT),
        TokenPair("ErrorText on SurfaceElevated", ErrorText, SurfaceElevated, 6.35, TEXT),
        TokenPair("ErrorText on SurfaceOverlay", ErrorText, SurfaceOverlay, 5.80, TEXT),
        TokenPair("ErrorText in bubble", ErrorText, PrimaryContainer, 4.77, TEXT),
        TokenPair("OnErrorContainer on ErrorContainer", OnErrorContainer, ErrorContainer, 8.11, TEXT),
    )

    private val uiPairs = listOf(
        TokenPair("Error glyph/fill on Black", Error, Black, 4.10, UI),
        TokenPair("Success glyph in bubble", Success, PrimaryContainer, 3.90, UI),
        TokenPair("GhostViolet on GhostVioletContainer (UI only)", GhostViolet, GhostVioletContainer, 4.97, UI),
        TokenPair("Outline on Black", Outline, Black, 4.28, UI),
        TokenPair("Outline on SurfaceElevated", Outline, SurfaceElevated, 3.75, UI),
        TokenPair("Outline on SurfaceOverlay", Outline, SurfaceOverlay, 3.43, UI),
        TokenPair("ttlFresh arc on track", NexaPalette.TtlFresh, OutlineVariant, 3.97, UI),
        TokenPair("ttlAging arc on track", NexaPalette.TtlAging, OutlineVariant, 5.11, UI),
        TokenPair("ttlCriticalOnContainer arc on track", NexaPalette.TtlCriticalOnContainer, OutlineVariant, 4.94, UI),
    )

    /** Status-bar labels and glyphs sit on Surface (#121215); listed under the palette in docs/DESIGN_SYSTEM.md. */
    private val statusBarPairs = listOf(
        TokenPair("Muted label on Surface", OnSurfaceMuted, Surface, 6.53, TEXT),
        TokenPair("Warning label on Surface", Warning, Surface, 7.08, TEXT),
        TokenPair("Success count on Surface", Success, Surface, 5.60, TEXT),
        TokenPair("ErrorText label on Surface", ErrorText, Surface, 6.84, TEXT),
        TokenPair("Ghost marker on Surface", GhostViolet, Surface, 6.61, UI),
        TokenPair("Error glyph on Surface", Error, Surface, 3.87, UI),
    )

    @Test
    fun textPairsMeetBodyTextMinimum() = assertAll(textPairs)

    @Test
    fun uiAndIconPairsMeetNonTextMinimum() = assertAll(uiPairs)

    @Test
    fun statusBarPairsMeetMinimums() = assertAll(statusBarPairs)

    @Test
    fun errorIsFillAndIconOnly() {
        // #A85C5C fails as text on every surface and as a glyph inside a bubble, which is why
        // ErrorText (#D08A8A) exists.
        listOf(Surface, SurfaceElevated, SurfaceOverlay).forEach { bg ->
            assertTrue(contrast(Error, bg) < TEXT)
        }
        assertEquals(2.70, contrast(Error, PrimaryContainer), TOLERANCE)
        assertTrue(contrast(Error, PrimaryContainer) < UI)
    }

    @Test
    fun ttlCriticalArcFailsOnTrackSoContainerVariantIsUsed() {
        assertEquals(2.79, contrast(NexaPalette.TtlCritical, OutlineVariant), TOLERANCE)
        assertTrue(contrast(NexaPalette.TtlCritical, OutlineVariant) < UI)
        assertTrue(contrast(NexaPalette.TtlCriticalOnContainer, OutlineVariant) >= UI)
    }

    @Test
    fun whiteOnPrimaryWouldFailSoOnPrimaryIsBlack() {
        assertEquals(3.40, contrast(Color.White, Primary), TOLERANCE)
        assertTrue(contrast(Color.White, Primary) < TEXT)
    }

    @Test
    fun ghostAndStandardShareEveryNonAccentColour() {
        val ghost = GhostNexaColors
        val standard = StandardNexaColors
        assertEquals(standard.copy(accent = ghost.accent, accentContainer = ghost.accentContainer, isGhost = true), ghost)
        assertEquals(Color(0xFF00D4FF), standard.accent)
        assertEquals(Color(0xFFA58CE0), ghost.accent)
    }

    private fun assertAll(pairs: List<TokenPair>) {
        pairs.forEach { p ->
            val ratio = contrast(p.fg, p.bg)
            assertEquals("${p.name} documented ratio", p.documented, ratio, TOLERANCE)
            assertTrue("${p.name}: %.2f < %.1f".format(ratio, p.min), ratio >= p.min)
        }
    }

    private companion object {
        const val TEXT = 4.5
        const val UI = 3.0
        const val TOLERANCE = 0.006

        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }

        fun luminance(c: Color): Double =
            0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

        fun contrast(a: Color, b: Color): Double {
            val la = luminance(a)
            val lb = luminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }
    }
}
