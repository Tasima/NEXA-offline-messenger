package com.asylo.nexa.core.designsystem.component.ephemeral

import com.asylo.nexa.core.designsystem.theme.StandardNexaColors
import org.junit.Assert.assertEquals
import org.junit.Test

/** TtlPhase thresholds (50 / 80 / 100%) and the EphemeralText decay curve. */
class EphemeralMathTest {

    @Test
    fun ttlPhaseThresholds() {
        assertEquals(TtlPhase.Fresh, ttlPhaseOf(0f))
        assertEquals(TtlPhase.Fresh, ttlPhaseOf(0.499f))
        assertEquals(TtlPhase.Aging, ttlPhaseOf(0.5f))
        assertEquals(TtlPhase.Aging, ttlPhaseOf(0.8f))
        assertEquals(TtlPhase.Critical, ttlPhaseOf(0.801f))
        assertEquals(TtlPhase.Critical, ttlPhaseOf(0.999f))
        assertEquals(TtlPhase.Expired, ttlPhaseOf(1f))
        assertEquals(TtlPhase.Expired, ttlPhaseOf(1.7f))
    }

    @Test
    fun ttlPhaseIsSafeForOddInputs() {
        assertEquals(TtlPhase.Fresh, ttlPhaseOf(-0.2f))
        assertEquals(TtlPhase.Fresh, ttlPhaseOf(Float.NaN))
    }

    @Test
    fun ttlArcColours() {
        val c = StandardNexaColors
        assertEquals(c.ttlFresh, ttlArcColor(TtlPhase.Fresh, c))
        assertEquals(c.ttlAging, ttlArcColor(TtlPhase.Aging, c))
        // #A85C5C fails on the track (2.79:1), so the critical arc is always #D08A8A.
        assertEquals(c.ttlCriticalOnContainer, ttlArcColor(TtlPhase.Critical, c))
        assertEquals(c.ttlCriticalOnContainer, ttlArcColor(TtlPhase.Expired, c))
    }

    @Test
    fun ephemeralIsUntouchedForTheFirstHalf() {
        listOf(0f, 0.25f, 0.5f).forEach { c ->
            assertEquals(1f, ephemeralAlpha(c), EPS)
            assertEquals(0f, ephemeralBlur(c), EPS)
            assertEquals(0f, ephemeralColorFraction(c), EPS)
        }
    }

    @Test
    fun ephemeralAlphaFadesFromOneToPointThree() {
        assertEquals(0.65f, ephemeralAlpha(0.75f), EPS)
        assertEquals(0.3f, ephemeralAlpha(1f), EPS)
        assertEquals(0.3f, ephemeralAlpha(2f), EPS)
    }

    @Test
    fun ephemeralBlurGrowsToFourDp() {
        assertEquals(2f, ephemeralBlur(0.75f), EPS)
        assertEquals(4f, ephemeralBlur(1f), EPS)
        assertEquals(4f, ephemeralBlur(5f), EPS)
    }

    @Test
    fun ephemeralColourShiftsOnlyInTheFinalTwentyPercent() {
        assertEquals(0f, ephemeralColorFraction(0.8f), EPS)
        assertEquals(0.5f, ephemeralColorFraction(0.9f), EPS)
        assertEquals(1f, ephemeralColorFraction(1f), EPS)
    }

    @Test
    fun ephemeralProgressClampsAndHandlesNaN() {
        assertEquals(0f, ephemeralProgress(-1f), EPS)
        assertEquals(1f, ephemeralProgress(3f), EPS)
        assertEquals(1f, ephemeralAlpha(Float.NaN), EPS)
        assertEquals(0f, ephemeralColorFraction(Float.NaN), EPS)
    }

    private companion object {
        const val EPS = 1e-4f
    }
}
