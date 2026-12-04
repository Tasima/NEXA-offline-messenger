// ConversationsRoute - Entry point of the Chats tab (conversation list + New-chat sheet).
package com.asylo.nexa.feature.conversations

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.rememberPermissionGranted
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * Chats tab root (blueprint 5.5). The shell draws the GlobalStatusBar above and the navigation
 * bar below; Back from here exits the app (handled by the shell) unless a search query is set,
 * which Back clears first.
 *
 * - Search (names and fingerprints) and All / Connected / Trusted / Blocked filters ("All"
 *   excludes BLOCKED). The query lives in a saveable `TextFieldState` (survives process death).
 * - Mesh banner only when blocking: No access [Allow] -> [onFixPermissions]; Bluetooth & Wi-Fi off
 *   [Turn on] (system settings); Relay paused (Android stopped the service) [Restart] -> the
 *   mesh controller's restart; Mesh off [Open Nearby] -> [onOpenNearby].
 * - Rows: tap -> [onOpenChat]; long-press / "Peer details" action -> [onOpenPeer]. No unread badge.
 * - "New chat" FAB -> sheet: Scan -> [onOpenScanner]; Nearby -> [onOpenNearby]; known contacts ->
 *   [onOpenChat]; New group -> [onOpenGroups].
 */
@Composable
fun ConversationsRoute(
    onOpenChat: (peerId: String) -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenGroups: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val nearbyGranted = rememberPermissionGranted(PermissionGroup.Nearby)
    val viewModel: ConversationsViewModel = viewModel(
        factory = ConversationsViewModel.factory(features, nearbyGranted),
    )
    LaunchedEffect(viewModel, nearbyGranted) {
        viewModel.onAction(ConversationsAction.NearbyPermissionChanged(nearbyGranted))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val query = rememberTextFieldState()
    LaunchedEffect(viewModel, query) {
        snapshotFlow { query.text.toString() }.collect { viewModel.onAction(ConversationsAction.QueryChanged(it)) }
    }

    val context = LocalContext.current
    val navigation = remember(onOpenChat, onOpenPeer, onOpenScanner, onOpenNearby, onOpenGroups, onFixPermissions, context) {
        ConversationsNavigation(
            onOpenChat = onOpenChat,
            onOpenPeer = onOpenPeer,
            onOpenScanner = onOpenScanner,
            onOpenNearby = onOpenNearby,
            onOpenGroups = onOpenGroups,
            onFixPermissions = onFixPermissions,
            onTurnOnRadios = { openWirelessSettings(context) },
        )
    }
    ConversationsScreen(
        state = state,
        query = query,
        onAction = viewModel::onAction,
        navigation = navigation,
        modifier = modifier,
    )
}

/** Radios can't be switched on for the user (BLUETOOTH_CONNECT): open the system page instead. */
private fun openWirelessSettings(context: Context) {
    val intents = listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
    for (action in intents) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next, more generic settings page.
        }
    }
}
