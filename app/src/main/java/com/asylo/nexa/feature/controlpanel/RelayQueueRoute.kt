// RelayQueueRoute - Entry point of the relay queue (own queued messages + carried bundles).
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Relay queue (blueprint 5.14; `RelayQueueScreen.kt`).
 *
 * P5 builds:
 * - "Relay queue · Messages wait up to 1 hour for a route, then NEXA stops trying."
 * - YOUR MESSAGES rows: 32dp TtlIndicator, "To <name>", EphemeralText("Queued · 42 min left"),
 *   "Tried n relays"; tap -> [onOpenChat]. Ring progress = (now - bundle.timestamp) /
 *   STORE_AND_FORWARD_TTL_MS, never `PendingBundleEntity.expiryAt`.
 * - CARRYING FOR OTHERS: count only, with the privacy note. Empty: "Nothing waiting."
 * - Data: `MessagingRepository.relayQueue`, names from peerContacts.
 */
@Composable
fun RelayQueueRoute(
    onBack: () -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_relay_queue), onBack = onBack, modifier = modifier)
}
