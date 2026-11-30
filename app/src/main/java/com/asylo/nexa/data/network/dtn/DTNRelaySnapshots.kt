// DTNRelaySnapshots - Pure helpers for DTN delivery states and the read-only relay queue view.
package com.asylo.nexa.data.network.dtn

/** One bundle this device created and still holds. */
data class OutboundBundleRaw(
    val bundleId: String,
    val destinationId: String,
    val createdAt: Long,
    val state: DTNMessageState,
    val attemptedPeerCount: Int,
)

/** Transport-level snapshot; mapped to the domain RelayQueueSnapshot by the messaging layer. */
data class RelayQueueSnapshotRaw(
    val own: List<OutboundBundleRaw> = emptyList(),
    val carryingForOthers: Int = 0,
)

object DTNRelaySnapshots {
    /** Delivery-status entries kept in memory; the oldest are dropped beyond this. */
    const val MAX_STATUS_ENTRIES = 2_000

    /**
     * Final state when the relay window or hop budget runs out. A bundle a relay already
     * accepted stays IN_MESH (it may still arrive); anything else is EXPIRED, not FAILED.
     */
    fun stateOnExpiry(current: DTNMessageState): DTNMessageState =
        if (current == DTNMessageState.IN_MESH) DTNMessageState.IN_MESH else DTNMessageState.EXPIRED

    /** Returns [current] with [bundleId] set to [status], capped at [MAX_STATUS_ENTRIES] (insertion order). */
    fun withStatus(
        current: Map<String, DTNMessageState>,
        bundleId: String,
        status: DTNMessageState,
        cap: Int = MAX_STATUS_ENTRIES,
    ): Map<String, DTNMessageState> {
        val next = LinkedHashMap<String, DTNMessageState>(current)
        next.remove(bundleId)
        next[bundleId] = status
        if (next.size > cap) {
            val iterator = next.keys.iterator()
            repeat(next.size - cap) {
                iterator.next()
                iterator.remove()
            }
        }
        return next
    }

    /** Caller holds the pending-list lock. */
    fun snapshot(
        pending: List<DTNBundle.PendingMessage>,
        deviceId: String,
        statuses: Map<String, DTNMessageState>,
    ): RelayQueueSnapshotRaw {
        val own = ArrayList<OutboundBundleRaw>()
        var others = 0
        for (message in pending) {
            val bundle = message.bundle
            if (bundle.sourceID == deviceId) {
                own += OutboundBundleRaw(
                    bundleId = bundle.bundleID,
                    destinationId = bundle.destinationID,
                    createdAt = bundle.timestamp,
                    state = statuses[bundle.bundleID] ?: message.state,
                    attemptedPeerCount = message.attemptedPeers.size,
                )
            } else {
                others++
            }
        }
        return RelayQueueSnapshotRaw(own = own, carryingForOthers = others)
    }
}
