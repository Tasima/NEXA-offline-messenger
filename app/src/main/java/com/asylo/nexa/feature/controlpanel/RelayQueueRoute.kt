// RelayQueueRoute - Entry point of the relay queue (own queued messages + carried bundles).
package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.di.FeatureDependencies
import com.asylo.nexa.di.LocalFeatureDependencies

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
    val features = LocalFeatureDependencies.current
    val viewModel: RelayQueueViewModel = viewModel(factory = relayQueueViewModelFactory(features))
    val state by viewModel.state.collectAsStateWithLifecycle()
    RelayQueueScreen(state = state, onBack = onBack, onOpenChat = onOpenChat, modifier = modifier)
}

private fun relayQueueViewModelFactory(features: FeatureDependencies) = viewModelFactory {
    initializer {
        RelayQueueViewModel(messaging = features.messagingRepository, networking = features.networkingRepository)
    }
}
