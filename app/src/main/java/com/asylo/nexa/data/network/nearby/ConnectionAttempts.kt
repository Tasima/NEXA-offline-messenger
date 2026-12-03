// ConnectionAttempts - Pending connection requests, so a late failure of one the user withdrew stays quiet.
package com.asylo.nexa.data.network.nearby

import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks each `requestConnection` until its Task completes. NearbyService.cancelConnection marks the
 * pending one withdrawn: Nearby's disconnect may then fail that Task, and the failure is the user's
 * own Cancel, not an error to toast or report. Thread-safe: requests start on the main thread and
 * their listeners run on NearbyService's executor.
 */
internal class ConnectionAttempts {

    class Attempt internal constructor(val endpointId: String) {
        @Volatile
        var withdrawn: Boolean = false
            internal set
    }

    private val pending = ConcurrentHashMap<String, Attempt>()

    /** A request to [endpointId] starts; it replaces an earlier one still pending. */
    fun start(endpointId: String): Attempt = Attempt(endpointId).also { pending[endpointId] = it }

    /** The user withdrew the pending request to [endpointId], if there is one. */
    fun withdraw(endpointId: String) {
        pending[endpointId]?.withdrawn = true
    }

    /** [attempt]'s Task completed; returns whether the user had withdrawn it. */
    fun finish(attempt: Attempt): Boolean {
        pending.remove(attempt.endpointId, attempt)
        return attempt.withdrawn
    }

    /** Visible for tests: endpoints with a request still pending. */
    val pendingEndpoints: Set<String> get() = pending.keys.toSet()
}
