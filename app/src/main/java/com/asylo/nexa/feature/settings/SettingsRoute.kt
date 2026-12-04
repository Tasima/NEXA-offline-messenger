// SettingsRoute - Entry point of Settings.
package com.asylo.nexa.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.PermissionState
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.permissions.rememberPermissionState
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * Settings (blueprint 5.15; [SettingsScreen]). Logging out changes the session; the shell
 * switches to the signed-out graph by itself.
 *
 * - ACCOUNT: account row -> [onOpenProfileEdit] (Ghost: "Ghost identity" + fingerprint, no
 *   chevron); "Stay signed in" (Ghost: on, locked); Log out / "Sign out of Ghost" with the
 *   confirm copy from 5.15 -> `SessionRepository.signOut()`.
 * - SECURITY: "Message security: Open (not encrypted)" -> [onOpenSafety].
 * - PERMISSIONS: Nearby / Camera / Notifications with text status via `core/permissions`.
 * - NOTIFICATIONS: "Message alerts: Not available yet"; system notification settings.
 * - ACCESSIBILITY: Reduce motion (System / On / Off) -> `uiPreferences.setReduceMotion`.
 * - MESH & STORAGE: "Relay window: 1 hour (fixed)"; "History: last 500 messages kept per account",
 *   then the storage note (Android backup copies no NEXA file; res/xml/data_extraction_rules.xml).
 * - ABOUT: version from PackageManager; About -> [onOpenAbout].
 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenSafety: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val viewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    session = features.sessionRepository,
                    settings = features.settingsRepository,
                    identity = features.identityRepository,
                    uiPreferences = features.uiPreferencesRepository,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val askedFlags = features.uiPreferencesRepository
    val nearby = rememberPermissionState(PermissionGroup.Nearby, askedFlags)
    val camera = rememberPermissionState(PermissionGroup.Camera, askedFlags)
    val notifications = rememberPermissionState(PermissionGroup.Notifications, askedFlags)
    val notificationsEnabled = rememberNotificationsEnabled()
    val permissionStates = mapOf(
        PermissionKind.Nearby to nearby,
        PermissionKind.Camera to camera,
        PermissionKind.Notifications to notifications,
    )
    val permissions = permissionStates.map { (kind, permission) ->
        PermissionRowUi(
            kind = kind,
            status = permission.status,
            // Below Android 13 there is no runtime permission, so "granted" says nothing on its own.
            turnedOffInSystem = kind == PermissionKind.Notifications &&
                permission.status == PermissionStatus.Granted &&
                !notificationsEnabled,
        )
    }
    val appVersion = remember(context) { readAppVersion(context) }

    SettingsScreen(
        state = state,
        permissions = permissions,
        appVersion = appVersion,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenProfileEdit = onOpenProfileEdit,
        onOpenSafety = onOpenSafety,
        onOpenAbout = onOpenAbout,
        onPermissionAction = { kind ->
            if (permissions.any { it.kind == kind && it.turnedOffInSystem }) {
                openNotificationSettings(context)
            } else {
                permissionStates[kind]?.let(::resolvePermission)
            }
        },
        onOpenNotificationSettings = { openNotificationSettings(context) },
        modifier = modifier,
    )
}

/** Whether NEXA's notifications are switched on in system settings, re-read on every resume. */
@Composable
private fun rememberNotificationsEnabled(): Boolean {
    val context = LocalContext.current
    val enabled = remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        enabled.value = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    return enabled.value
}

/** Shows the system dialog, or app settings once Android no longer shows it. */
private fun resolvePermission(permission: PermissionState) {
    if (permission.status == PermissionStatus.PermanentlyDenied) permission.openAppSettings() else permission.request()
}

private fun readAppVersion(context: Context): AppVersionUi? = runCatching {
    val manager = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        manager.getPackageInfo(context.packageName, 0)
    }
    AppVersionUi(name = info.versionName.orEmpty(), code = PackageInfoCompat.getLongVersionCode(info))
}.getOrNull()

/** App notification settings on API 26+, else the app details page. */
private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
