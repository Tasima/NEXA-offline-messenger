// DeliveryModels - UI delivery states and the pure glyph / tint / motion / caption rules.
package com.asylo.nexa.core.designsystem.component.ephemeral

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaColors

/**
 * Delivery state of an outgoing message as the UI shows it. Mapped from the domain state by the
 * feature layer (the design system never imports `core/domain`). [Sending] is optimistic and
 * UI-only; [Delivered] means "Sent directly" (handed to a connected recipient), never "read".
 */
enum class DeliveryIndicator { Sending, Queued, Forwarded, Delivered, Expired, Failed, Unknown }

/** The motion a delivery glyph plays (always [DeliveryMotion.None] when Reduce motion is on). */
enum class DeliveryMotion { None, Spinner, Pulse, Rotate }

/** Queued pulse: alpha 0.5 <-> 1.0, reversing. */
const val QUEUED_PULSE_MIN_ALPHA = 0.5f
const val QUEUED_PULSE_MAX_ALPHA = 1f

/**
 * Glyph for [state], or null when no glyph is drawn: [DeliveryIndicator.Unknown] has none and
 * [DeliveryIndicator.Sending] draws a spinner unless motion is reduced (then `schedule`).
 */
@DrawableRes
fun deliveryGlyph(state: DeliveryIndicator, reducedMotion: Boolean): Int? = when (state) {
    DeliveryIndicator.Sending -> if (reducedMotion) NexaIcons.Schedule else null
    DeliveryIndicator.Queued -> NexaIcons.Schedule
    DeliveryIndicator.Forwarded -> NexaIcons.Sync
    DeliveryIndicator.Delivered -> NexaIcons.Done
    DeliveryIndicator.Expired -> NexaIcons.TimerOff
    DeliveryIndicator.Failed -> NexaIcons.Error
    DeliveryIndicator.Unknown -> null
}

/**
 * Motion for [state]: Sending spins, Queued pulses, Forwarded rotates only while [retrying]
 * (inside the 1h relay window). Everything is static when [reducedMotion].
 */
fun deliveryMotion(state: DeliveryIndicator, retrying: Boolean, reducedMotion: Boolean): DeliveryMotion =
    when {
        reducedMotion -> DeliveryMotion.None
        state == DeliveryIndicator.Sending -> DeliveryMotion.Spinner
        state == DeliveryIndicator.Queued -> DeliveryMotion.Pulse
        state == DeliveryIndicator.Forwarded && retrying -> DeliveryMotion.Rotate
        else -> DeliveryMotion.None
    }

/**
 * Glyph tint. Sending: muted. Queued / Forwarded: Warning. Delivered: Success. Expired / Failed:
 * `#D08A8A` inside a bubble ([onContainer]), Error elsewhere.
 */
fun deliveryTint(state: DeliveryIndicator, onContainer: Boolean, colors: NexaColors): Color = when (state) {
    DeliveryIndicator.Sending, DeliveryIndicator.Unknown -> colors.onSurfaceMuted
    DeliveryIndicator.Queued, DeliveryIndicator.Forwarded -> colors.warning
    DeliveryIndicator.Delivered -> colors.success
    DeliveryIndicator.Expired, DeliveryIndicator.Failed ->
        if (onContainer) colors.ttlCriticalOnContainer else colors.error
}

/**
 * Caption colour. Error (#A85C5C) is never text, so Expired / Failed captions always use
 * ErrorText; the rest stay muted (the glyph carries the state hue).
 */
fun deliveryCaptionColor(state: DeliveryIndicator, colors: NexaColors): Color = when (state) {
    DeliveryIndicator.Expired, DeliveryIndicator.Failed -> colors.errorText
    else -> colors.onSurfaceMuted
}

/**
 * Caption / TalkBack string for [state] (table in docs/DESIGN_SYSTEM.md, "Time and delivery"):
 * Queued uses the "time left" form when [hasTimeLeft]; Forwarded depends on [retrying];
 * Failed uses the "reason" form when [hasReason].
 */
@StringRes
fun deliveryCaptionRes(
    state: DeliveryIndicator,
    retrying: Boolean,
    hasTimeLeft: Boolean = false,
    hasReason: Boolean = false,
): Int = when (state) {
    DeliveryIndicator.Sending -> R.string.delivery_sending
    DeliveryIndicator.Queued -> if (hasTimeLeft) R.string.delivery_queued_time_left else R.string.delivery_queued
    DeliveryIndicator.Forwarded ->
        if (retrying) R.string.delivery_forwarded_retrying else R.string.delivery_forwarded_closed
    DeliveryIndicator.Delivered -> R.string.delivery_delivered
    DeliveryIndicator.Expired -> R.string.delivery_expired
    DeliveryIndicator.Failed -> if (hasReason) R.string.delivery_failed_reason else R.string.delivery_failed
    DeliveryIndicator.Unknown -> R.string.delivery_unknown
}
