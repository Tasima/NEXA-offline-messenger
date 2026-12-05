// DeliveryState - What the UI may honestly say about an outgoing message.
package com.asylo.nexa.core.domain.model

/**
 * Delivery state of an outgoing message as far as this device can know it.
 *
 * NEXA has no end-to-end acknowledgement: [DELIVERED] only means the bytes were handed to a
 * directly connected recipient, and [FORWARDED] means a relay accepted the bundle. States live
 * in memory, so messages from before a restart report [UNKNOWN].
 */
enum class DeliveryState {
    QUEUED,
    FORWARDED,
    DELIVERED,
    EXPIRED,
    FAILED,
    UNKNOWN,
}
