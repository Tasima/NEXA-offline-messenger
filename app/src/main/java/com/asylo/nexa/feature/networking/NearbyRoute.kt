// NearbyRoute - Entry point of the Nearby tab (discovery and connections).
package com.asylo.nexa.feature.networking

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
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.permissions.rememberPermissionState
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.FeatureDependencies
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.controlpanel.locationProviderRequired
import com.asylo.nexa.feature.controlpanel.rememberSystemPanelOpener
import kotlinx.coroutines.launch

/**
 * Nearby tab root (blueprint 5.9; [NearbyScreen]). Back returns to Chats (shell rule).
 *
 * - Top bar "Nearby" with [qr_code_scanner] -> [onOpenScanner] and [refresh] (restarts discovery
 *   only: `MeshController.restartDiscovery()`); PullToRefreshBox.
 * - Mesh card, sections CONNECTED ([Message] -> [onOpenChat]), IN RANGE and NOT IDENTIFIED (connect
 *   state machine; a completed connect opens the chat), BLOCKED (collapsed; row -> [onOpenPeer]).
 * - Gates: PermissionsMissing [Allow] -> [onFixPermissions] / Open settings; RadiosOff -> system
 *   panels or [onOpenControlPanel]; LocationOff (API <= 30); Starting; Failed; NotScanning;
 *   ScanningPaused; Empty [Show my code] -> [onShowMyCode], [Scan a code] -> [onOpenScanner].
 */
@Composable
fun NearbyRoute(
    onOpenChat: (peerId: String) -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenControlPanel: () -> Unit,
    onShowMyCode: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val permission = rememberPermissionState(PermissionGroup.Nearby, features.uiPreferencesRepository)
    val viewModel: NearbyViewModel = viewModel(factory = nearbyViewModelFactory(features, permission.status))
    val permissionStatus = permission.status
    LaunchedEffect(permissionStatus) { viewModel.onAction(NearbyAction.PermissionChanged(permissionStatus)) }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is NearbyEvent.OpenChat -> onOpenChat(event.deviceId)
            is NearbyEvent.ShowMessage -> scope.launch { snackbar.showSnackbar(event.text.asString(context)) }
        }
    }

    val openPanel = rememberSystemPanelOpener()
    val callbacks = remember(onOpenChat, onOpenPeer, onOpenScanner, onOpenControlPanel, onShowMyCode, onFixPermissions, openPanel, permission) {
        NearbyCallbacks(
            onOpenChat = onOpenChat,
            onOpenPeer = onOpenPeer,
            onOpenScanner = onOpenScanner,
            onOpenControlPanel = onOpenControlPanel,
            onShowMyCode = onShowMyCode,
            onFixPermissions = onFixPermissions,
            onOpenAppSettings = permission::openAppSettings,
            onOpenPanel = openPanel,
        )
    }
    NearbyScreen(
        state = state,
        onAction = viewModel::onAction,
        callbacks = callbacks,
        modifier = modifier,
        snackbarHostState = snackbar,
    )
}

private fun nearbyViewModelFactory(features: FeatureDependencies, initialPermission: PermissionStatus) = viewModelFactory {
    initializer {
        NearbyViewModel(
            networking = features.networkingRepository,
            mesh = features.meshController,
            deviceStatus = features.deviceStatusRepository,
            selfDeviceId = features.deviceIdProvider,
            initialPermission = initialPermission,
            locationRequired = locationProviderRequired,
        )
    }
}
