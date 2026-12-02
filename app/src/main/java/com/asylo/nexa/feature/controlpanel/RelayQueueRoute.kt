// RelayQueueRoute - Entry point of the relay queue (own queued messages + carried bundles).
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.feature.networking.ConnectivityDependencies

/**
 * Relay queue (blueprint 5.14; [RelayQueueScreen]).
 *
 * - "Messages wait up to 1 hour for a route, then NEXA stops trying."
 * - YOUR MESSAGES rows: 32dp TtlIndicator, "To <name>", EphemeralText("Queued · 42 minutes left"),
 *   "Tried n relays"; tap -> [onOpenChat]. Ring progress = (now - bundle timestamp) / relay window.
 * - CARRYING FOR OTHERS: count only, with the privacy note. Empty: "Nothing waiting".
 */
@Composable
fun RelayQueueRoute(
    onBack: () -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: RelayQueueViewModel = viewModel(factory = relayQueueViewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    RelayQueueScreen(state = state, onBack = onBack, onOpenChat = onOpenChat, modifier = modifier)
}

private val relayQueueViewModelFactory = viewModelFactory {
    initializer {
        val deps = ConnectivityDependencies.current
        RelayQueueViewModel(messaging = deps.messaging(), networking = deps.networking())
    }
}
