// PermissionsPrimerRoute - Entry point of the nearby-messaging permissions primer.
package com.asylo.nexa.feature.onboarding.permissions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.rememberPermissionState
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * Permissions primer (blueprint 5.4). The shell opens it automatically after sign-in when Nearby
 * permissions are missing and the primer was never completed (first run), and on demand ("fix").
 *
 * - Nearby [Needed] and, on API 33+, notifications [Optional] are requested from their cards via
 *   `core/permissions` ([rememberPermissionState] re-checks them on every resume).
 * - Bluetooth off and (API <= 30) Location off open the matching system settings.
 * - Camera is only mentioned: it is asked when the user scans. Storage, media and microphone are
 *   never requested.
 * - `permissionsPrimerDone` is written on every exit path (see [PermissionsPrimerViewModel]).
 *
 * @param firstRun true when shown automatically after the first sign-in.
 * @param onDone Continue: returns to Conversations (first run) or to the caller (fix).
 * @param onBack same destination as [onDone].
 */
@Composable
fun PermissionsPrimerRoute(
    firstRun: Boolean,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val uiPreferences = features.uiPreferencesRepository
    val viewModel: PermissionsPrimerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                PermissionsPrimerViewModel(
                    deviceStatusRepository = features.deviceStatusRepository,
                    meshController = features.meshController,
                    uiPreferences = uiPreferences,
                    firstRun = firstRun,
                    locationNeeded = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val nearby = rememberPermissionState(PermissionGroup.Nearby, uiPreferences)
    val notifications = rememberPermissionState(PermissionGroup.Notifications, uiPreferences)
    val notificationsApply = PermissionGroup.Notifications.permissions().isNotEmpty()
    val nearbyStatus = nearby.status
    val notificationStatus = if (notificationsApply) notifications.status else null
    LaunchedEffect(nearbyStatus, notificationStatus) {
        viewModel.onAction(PermissionsPrimerAction.PermissionsChanged(nearbyStatus, notificationStatus))
    }

    PermissionsPrimerScreen(
        state = state,
        onAction = { action ->
            viewModel.onAction(action)
            when (action) {
                PermissionsPrimerAction.Continue, PermissionsPrimerAction.ContinueWithoutNearby -> onDone()
                PermissionsPrimerAction.Back -> onBack()
                is PermissionsPrimerAction.PermissionsChanged -> Unit
            }
        },
        onRequestNearby = nearby::request,
        onRequestNotifications = notifications::request,
        onOpenAppSettings = nearby::openAppSettings,
        onOpenBluetoothSettings = { context.openSettings(Settings.ACTION_BLUETOOTH_SETTINGS) },
        onOpenLocationSettings = { context.openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        modifier = modifier,
    )
}

private fun Context.openSettings(action: String) {
    try {
        startActivity(Intent(action))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
