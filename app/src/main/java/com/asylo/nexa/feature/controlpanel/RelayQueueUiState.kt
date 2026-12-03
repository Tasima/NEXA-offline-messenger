// RelayQueueUiState - UI state of the relay queue and the pure relay-window maths (blueprint 5.14).
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.OutboundBundleInfo
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.feature.networking.PeerLabelUi
import com.asylo.nexa.feature.networking.PeerLabels
import kotlin.math.ceil

@Immutable
data class RelayQueueUiState(
    val isLoading: Boolean = true,
    val own: List<QueuedBundleUi> = emptyList(),
    /** Bundles carried for other people: a count only, contents are never shown. */
    val carryingForOthers: Int = 0,
) {
    val isEmpty: Boolean get() = !isLoading && own.isEmpty() && carryingForOthers == 0
}

/**
 * One of this device's own queued bundles. The window runs from [createdAt] (the bundle's own
 * timestamp) to [windowEndsAt]; never from the store's sliding expiry.
 */
@Immutable
data class QueuedBundleUi(
    val bundleId: String,
    val destinationId: String,
    val to: PeerLabelUi,
    val state: DeliveryIndicator,
    val createdAt: Long,
    val windowEndsAt: Long,
    val attemptedPeerCount: Int,
)

object RelayQueueMapper {

    fun map(snapshot: RelayQueueSnapshot, contacts: Map<String, PeerProfile>): RelayQueueUiState = RelayQueueUiState(
        isLoading = false,
        own = snapshot.own.sortedBy { it.createdAt }.map { bundle -> row(bundle, contacts[bundle.destinationId]) },
        carryingForOthers = snapshot.carryingForOthers,
    )

    private fun row(bundle: OutboundBundleInfo, profile: PeerProfile?) = QueuedBundleUi(
        bundleId = bundle.bundleId,
        destinationId = bundle.destinationId,
        to = PeerLabels.of(bundle.destinationId, profile?.displayName, profile?.publicKey, profile?.publicKey),
        state = indicatorOf(bundle.state),
        createdAt = bundle.createdAt,
        windowEndsAt = bundle.relayWindowEndsAt,
        attemptedPeerCount = bundle.attemptedPeerCount,
    )

    fun indicatorOf(state: DeliveryState): DeliveryIndicator = when (state) {
        DeliveryState.QUEUED -> DeliveryIndicator.Queued
        DeliveryState.FORWARDED -> DeliveryIndicator.Forwarded
        DeliveryState.DELIVERED -> DeliveryIndicator.Delivered
        DeliveryState.EXPIRED -> DeliveryIndicator.Expired
        DeliveryState.FAILED -> DeliveryIndicator.Failed
        DeliveryState.UNKNOWN -> DeliveryIndicator.Unknown
    }

    /** Fraction of the relay window used: (now - createdAt) / (windowEndsAt - createdAt), from 0 to 1. */
    fun consumed(createdAt: Long, windowEndsAt: Long, now: Long): Float {
        val window = windowEndsAt - createdAt
        if (window <= 0L) return 1f
        return ((now - createdAt).toFloat() / window).coerceIn(0f, 1f)
    }

    /** Whole minutes left, rounded up so "0 minutes left" only shows once the window has closed. */
    fun minutesLeft(windowEndsAt: Long, now: Long): Int {
        val left = windowEndsAt - now
        if (left <= 0L) return 0
        return ceil(left / MINUTE_MS.toDouble()).toInt()
    }

    /**
     * True while a Queued or Forwarded bundle is inside its relay window. This phone retries only
     * Queued bundles; a Forwarded one is left to the relays that accepted it.
     */
    fun isWindowOpen(bundle: QueuedBundleUi, now: Long): Boolean =
        (bundle.state == DeliveryIndicator.Queued || bundle.state == DeliveryIndicator.Forwarded) && now < bundle.windowEndsAt

    private const val MINUTE_MS = 60_000L
}
