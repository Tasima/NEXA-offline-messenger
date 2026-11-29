// RelayQueueSnapshot - Read-only view of the DTN store-and-forward queue.
package com.asylo.nexa.core.domain.model

data class RelayQueueSnapshot(
    val own: List<OutboundBundleInfo> = emptyList(),
    /** Bundles this device carries for other people; contents are never shown. */
    val carryingForOthers: Int = 0,
)

data class OutboundBundleInfo(
    val bundleId: String,
    val destinationId: String,
    val createdAt: Long,
    val relayWindowEndsAt: Long,
    val state: DeliveryState,
    val attemptedPeerCount: Int,
)
