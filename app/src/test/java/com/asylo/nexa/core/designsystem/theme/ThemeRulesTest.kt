package com.asylo.nexa.core.designsystem.theme

import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.fingerprintGroups
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.designsystem.component.identiconCells
import com.asylo.nexa.core.ui.RelativeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec values (docs/DESIGN_SYSTEM.md, "Shapes" and "Dimensions") and the pure theme / helper rules. */
class ThemeRulesTest {

    @Test
    fun dimensMatchTheSpec() {
        val d = DefaultNexaDimens
        assertEquals(40.dp, d.statusBarMinHeight)
        assertEquals(52.dp, d.buttonHeight)
        assertEquals(44.dp, d.textButtonHeight)
        assertEquals(48.dp, d.minTouch)
        assertEquals(20.dp, d.ttlRing)
        assertEquals(2.dp, d.focusRing)
    }

    @Test
    fun motionTimingsMatchTheSpec() {
        val m = NexaMotion()
        assertFalse(m.reduced)
        assertEquals(1000, m.pulseMs)
        assertEquals(2000, m.rotationMs)
        assertEquals(800, m.criticalPulseMs)
    }

    @Test
    fun reducedMotionResolution() {
        assertTrue(resolveReducedMotion(ReducedMotionPreference.On, 1f))
        assertFalse(resolveReducedMotion(ReducedMotionPreference.Off, 0f))
        assertTrue(resolveReducedMotion(ReducedMotionPreference.System, 0f))
        assertFalse(resolveReducedMotion(ReducedMotionPreference.System, 1f))
        assertFalse(resolveReducedMotion(ReducedMotionPreference.System, 0.5f))
    }

    @Test
    fun colorSchemeIsTheFixedDarkMapping() {
        val s = NexaDarkColorScheme
        assertEquals(NexaPalette.Black, s.background)
        assertEquals(NexaPalette.Black, s.surface)
        assertEquals(NexaPalette.Surface, s.surfaceContainer)
        assertEquals(NexaPalette.SurfaceElevated, s.surfaceContainerHigh)
        assertEquals(NexaPalette.SurfaceOverlay, s.surfaceContainerHighest)
        assertEquals(NexaPalette.GhostViolet, s.tertiary)
        assertEquals(NexaPalette.Black, s.surfaceTint)
        assertEquals(NexaPalette.SecondaryContainer, s.secondaryContainer)
    }

    @Test
    fun fingerprintGrouping() {
        val hex = "7f3a91c20bd4e8155a0c33d1b8e04f7a2c6d91e0b3a85f4417c2d0e9a6b3f158"
        assertEquals(listOf("7F3A", "91C2", "0BD4", "E815"), fingerprintGroups(hex, FingerprintForm.Short))
        assertEquals(8, fingerprintGroups(hex, FingerprintForm.Verify).size)
        assertEquals(16, fingerprintGroups(hex, FingerprintForm.Full).size)
        assertEquals("7 F 3 A, 9 1 C 2", fingerprintSpoken(listOf("7F3A", "91C2")))
    }

    @Test
    fun identiconIsMirroredAndDeterministic() {
        val seed = ByteArray(32) { (it * 37 + 11).toByte() }
        val cells = identiconCells(seed)
        assertEquals(25, cells.size)
        for (row in 0 until 5) {
            assertEquals(cells[row * 5], cells[row * 5 + 4])
            assertEquals(cells[row * 5 + 1], cells[row * 5 + 3])
        }
        assertTrue(cells.contentEquals(identiconCells(seed.copyOf())))
        assertFalse(identiconCells(ByteArray(0)).any { it })
    }

    @Test
    fun relativeTime() {
        val now = 100_000_000L
        assertEquals(RelativeTime.None, RelativeTime.of(null, now))
        assertEquals(RelativeTime.Now, RelativeTime.of(now + 5_000L, now))
        assertEquals(RelativeTime.Minutes(59), RelativeTime.of(now - 59 * 60_000L - 1, now))
        assertEquals(RelativeTime.Days(1), RelativeTime.of(now - 86_400_000L, now))
    }
}
