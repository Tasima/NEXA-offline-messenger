package com.asylo.nexa.core.designsystem.component.ephemeral

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.GhostNexaColors
import com.asylo.nexa.core.designsystem.theme.StandardNexaColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The DeliveryStateIcon table (docs/DESIGN_SYSTEM.md, "Time and delivery") as pure mapping rules. */
class DeliveryModelsTest {

    private val colors = StandardNexaColors

    @Test
    fun glyphs() {
        assertNull(deliveryGlyph(DeliveryIndicator.Sending, reducedMotion = false))
        assertEquals(NexaIcons.Schedule, deliveryGlyph(DeliveryIndicator.Sending, reducedMotion = true))
        assertEquals(NexaIcons.Schedule, deliveryGlyph(DeliveryIndicator.Queued, false))
        assertEquals(NexaIcons.Sync, deliveryGlyph(DeliveryIndicator.Forwarded, false))
        assertEquals(NexaIcons.Done, deliveryGlyph(DeliveryIndicator.Delivered, false))
        assertEquals(NexaIcons.TimerOff, deliveryGlyph(DeliveryIndicator.Expired, false))
        assertEquals(NexaIcons.Error, deliveryGlyph(DeliveryIndicator.Failed, false))
        assertNull(deliveryGlyph(DeliveryIndicator.Unknown, false))
    }

    @Test
    fun motion() {
        assertEquals(DeliveryMotion.Spinner, deliveryMotion(DeliveryIndicator.Sending, false, false))
        assertEquals(DeliveryMotion.Pulse, deliveryMotion(DeliveryIndicator.Queued, true, false))
        assertEquals(DeliveryMotion.Rotate, deliveryMotion(DeliveryIndicator.Forwarded, retrying = true, reducedMotion = false))
        assertEquals(DeliveryMotion.None, deliveryMotion(DeliveryIndicator.Forwarded, retrying = false, reducedMotion = false))
        assertEquals(DeliveryMotion.None, deliveryMotion(DeliveryIndicator.Delivered, false, false))
        assertEquals(DeliveryMotion.None, deliveryMotion(DeliveryIndicator.Expired, false, false))
    }

    @Test
    fun everyStateIsStaticWhenMotionIsReduced() {
        DeliveryIndicator.entries.forEach { state ->
            listOf(true, false).forEach { retrying ->
                assertEquals(DeliveryMotion.None, deliveryMotion(state, retrying, reducedMotion = true))
            }
        }
    }

    @Test
    fun pulseRange() {
        assertEquals(0.5f, QUEUED_PULSE_MIN_ALPHA)
        assertEquals(1f, QUEUED_PULSE_MAX_ALPHA)
    }

    @Test
    fun tints() {
        assertEquals(colors.onSurfaceMuted, deliveryTint(DeliveryIndicator.Sending, true, colors))
        assertEquals(colors.warning, deliveryTint(DeliveryIndicator.Queued, true, colors))
        assertEquals(colors.warning, deliveryTint(DeliveryIndicator.Forwarded, false, colors))
        assertEquals(colors.success, deliveryTint(DeliveryIndicator.Delivered, true, colors))
        assertEquals(colors.ttlCriticalOnContainer, deliveryTint(DeliveryIndicator.Expired, onContainer = true, colors))
        assertEquals(colors.error, deliveryTint(DeliveryIndicator.Expired, onContainer = false, colors))
        assertEquals(colors.ttlCriticalOnContainer, deliveryTint(DeliveryIndicator.Failed, onContainer = true, colors))
        assertEquals(colors.error, deliveryTint(DeliveryIndicator.Failed, onContainer = false, colors))
    }

    @Test
    fun tintsAreIdenticalInGhostMode() {
        DeliveryIndicator.entries.forEach { state ->
            assertEquals(deliveryTint(state, true, colors), deliveryTint(state, true, GhostNexaColors))
        }
    }

    @Test
    fun errorCaptionsNeverUseTheFillOnlyErrorColour() {
        assertEquals(colors.errorText, deliveryCaptionColor(DeliveryIndicator.Failed, colors))
        assertEquals(colors.errorText, deliveryCaptionColor(DeliveryIndicator.Expired, colors))
        assertEquals(colors.onSurfaceMuted, deliveryCaptionColor(DeliveryIndicator.Queued, colors))
    }

    @Test
    fun captions() {
        assertEquals(R.string.delivery_sending, deliveryCaptionRes(DeliveryIndicator.Sending, false))
        assertEquals(R.string.delivery_queued, deliveryCaptionRes(DeliveryIndicator.Queued, true))
        assertEquals(
            R.string.delivery_queued_time_left,
            deliveryCaptionRes(DeliveryIndicator.Queued, true, hasTimeLeft = true),
        )
        assertEquals(R.string.delivery_forwarded_retrying, deliveryCaptionRes(DeliveryIndicator.Forwarded, true))
        assertEquals(R.string.delivery_forwarded_closed, deliveryCaptionRes(DeliveryIndicator.Forwarded, false))
        assertEquals(R.string.delivery_delivered, deliveryCaptionRes(DeliveryIndicator.Delivered, false))
        assertEquals(R.string.delivery_expired, deliveryCaptionRes(DeliveryIndicator.Expired, false))
        assertEquals(R.string.delivery_failed, deliveryCaptionRes(DeliveryIndicator.Failed, false))
        assertEquals(
            R.string.delivery_failed_reason,
            deliveryCaptionRes(DeliveryIndicator.Failed, false, hasReason = true),
        )
        assertEquals(R.string.delivery_unknown, deliveryCaptionRes(DeliveryIndicator.Unknown, false))
    }
}
