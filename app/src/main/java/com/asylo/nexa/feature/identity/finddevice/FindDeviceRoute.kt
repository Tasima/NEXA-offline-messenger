// FindDeviceRoute - Entry point of "find this scanned device nearby" (no GlobalStatusBar).
package com.asylo.nexa.feature.identity.finddevice

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Find [deviceId] after a Connect scan (blueprint 5.12; [FindDeviceScreen]).
 *
 * - "Find device · Device 3F2A 91C0" (device-ID prefix, not a fingerprint); wavy progress
 *   "Looking for this phone nearby..." [Cancel].
 * - BLOCKED -> "You blocked this device" [Unblock] [Cancel]; already connected or connected via
 *   `ensureActiveConnection(id, 10s)` -> [onOpenChat]; Cancel (button, top bar or system back)
 *   cancels the job and never opens the chat.
 * - NotFound sheet: [Open Nearby] -> [onOpenNearby]; [Save & message anyway] (warning; disabled
 *   in Trusted-only; saves an unknown device with no name and OPEN visibility).
 *
 * @param onBack returns to the scanner's caller (after the search was cancelled).
 * @param onOpenChat replaces this screen with Chat(deviceId).
 */
@Composable
fun FindDeviceRoute(
    deviceId: String,
    onBack: () -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    onOpenNearby: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val context = LocalContext.current
    val viewModel: FindDeviceViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                FindDeviceViewModel(
                    deviceId = deviceId,
                    session = features.sessionRepository,
                    networking = features.networkingRepository,
                    peers = features.peerRepository,
                    settings = features.settingsRepository,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // System back must cancel through the ViewModel first, so a connection that completes during
    // the exit transition can't open the chat on top of the previous screen.
    BackHandler { viewModel.onAction(FindDeviceAction.Cancel) }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is FindDeviceEvent.OpenChat -> onOpenChat(event.deviceId)
            FindDeviceEvent.Close -> onBack()
            FindDeviceEvent.OpenNearby -> onOpenNearby()
            is FindDeviceEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    FindDeviceScreen(
        state = state,
        onAction = viewModel::onAction,
        onOpenNearby = { viewModel.onAction(FindDeviceAction.OpenNearby) },
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
