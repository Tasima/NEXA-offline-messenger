// ControlPanelRoute - Entry point of "Connectivity & power".
package com.asylo.nexa.feature.controlpanel

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.rememberPermissionGranted
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.FeatureDependencies
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Connectivity & power (blueprint 5.13; [ControlPanelScreen]). Opened by a GlobalStatusBar tap
 * (single-top), the You row, or the Nearby radios-off gate.
 *
 * - Mesh card with the session-only Visible / Scanning toggles; missing access -> [onFixPermissions].
 * - RADIOS (system panels), Tor "Not available in this build" [Soon].
 * - CONNECTED NOW rows [Disconnect]; row tap -> [onOpenPeer].
 * - POWER card, battery-optimisation settings, relay power profiles [Soon].
 * - RELAY QUEUE summary "See all" -> [onOpenRelayQueue]; last contact; [Restart radios] (confirmed).
 */
@Composable
fun ControlPanelRoute(
    onBack: () -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenRelayQueue: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val granted = rememberPermissionGranted(PermissionGroup.Nearby)
    val viewModel: ControlPanelViewModel = viewModel(factory = controlPanelViewModelFactory(features, granted))
    LaunchedEffect(granted) { viewModel.onAction(ControlPanelAction.PermissionChanged(granted)) }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ControlPanelEvent.ShowMessage -> scope.launch { snackbar.showSnackbar(event.text.asString(context)) }
        }
    }

    val openPanel = rememberSystemPanelOpener()
    val callbacks = remember(onBack, onOpenPeer, onOpenRelayQueue, onFixPermissions, openPanel) {
        ControlPanelCallbacks(
            onBack = onBack,
            onOpenPeer = onOpenPeer,
            onOpenRelayQueue = onOpenRelayQueue,
            onFixPermissions = onFixPermissions,
            onOpenPanel = openPanel,
        )
    }
    ControlPanelScreen(
        state = state,
        onAction = viewModel::onAction,
        callbacks = callbacks,
        modifier = modifier,
        snackbarHostState = snackbar,
    )
}

private fun controlPanelViewModelFactory(features: FeatureDependencies, nearbyPermissionGranted: Boolean) = viewModelFactory {
    initializer {
        ControlPanelViewModel(
            networking = features.networkingRepository,
            mesh = features.meshController,
            deviceStatus = features.deviceStatusRepository,
            messaging = features.messagingRepository,
            selfDeviceId = features.deviceIdProvider,
            nearbyPermissionGranted = nearbyPermissionGranted,
            locationRequired = locationProviderRequired,
        )
    }
}
