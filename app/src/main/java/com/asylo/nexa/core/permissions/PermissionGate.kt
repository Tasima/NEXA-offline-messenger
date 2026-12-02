// PermissionGate - Compose permission state (launcher + asked flags) and a content gate.
package com.asylo.nexa.core.permissions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository

/**
 * Live state of one [PermissionGroup]: its [status], refreshed on every resume and after each
 * request, plus the two actions a screen offers ([request] and [openAppSettings]).
 */
@Stable
class PermissionState internal constructor(
    val group: PermissionGroup,
    private val statusState: MutableState<PermissionStatus>,
    private val onRequest: () -> Unit,
    private val onOpenSettings: () -> Unit,
) {
    val status: PermissionStatus get() = statusState.value

    val isGranted: Boolean get() = status == PermissionStatus.Granted

    /** Shows the system dialog; when [status] is PermanentlyDenied use [openAppSettings] instead. */
    fun request() = onRequest()

    /** Opens this app's system settings page (the only way out of PermanentlyDenied). */
    fun openAppSettings() = onOpenSettings()
}

/**
 * Remembers a [PermissionState] for [group].
 *
 * @param askedFlags stores whether the group was ever requested (`nexa_ui_prefs`), which is what
 *   separates NotRequested from PermanentlyDenied.
 * @param onResult called after each system dialog with whether the whole group is now granted.
 */
@Composable
fun rememberPermissionState(
    group: PermissionGroup,
    askedFlags: UiPreferencesRepository,
    onResult: (granted: Boolean) -> Unit = {},
): PermissionState {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val currentOnResult by rememberUpdatedState(onResult)

    val compute = {
        val permissions = group.permissions()
        resolvePermissionStatus(
            allGranted = PermissionUtils.hasAllPermissions(context, permissions),
            askedBefore = askedFlags.wasAsked(group.key),
            shouldShowRationale = activity != null &&
                permissions.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) },
        )
    }
    val status = remember(group) { mutableStateOf(compute()) }

    LifecycleResumeEffect(group) {
        status.value = compute()
        onPauseOrDispose { }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        askedFlags.markAsked(group.key)
        status.value = compute()
        currentOnResult(status.value == PermissionStatus.Granted)
    }

    return remember(group, launcher) {
        PermissionState(
            group = group,
            statusState = status,
            onRequest = {
                val permissions = group.permissions()
                if (permissions.isEmpty()) {
                    status.value = compute()
                    currentOnResult(status.value == PermissionStatus.Granted)
                } else {
                    launcher.launch(permissions.toTypedArray())
                }
            },
            onOpenSettings = { openAppSettings(context) },
        )
    }
}

/**
 * Shows [content] when [state] is granted, otherwise [denied] (which typically explains why the
 * permission is needed and offers `state.request()` or `state.openAppSettings()`).
 */
@Composable
fun PermissionGate(
    state: PermissionState,
    denied: @Composable (PermissionState) -> Unit,
    content: @Composable () -> Unit,
) {
    if (state.isGranted) content() else denied(state)
}

/** Whether every permission of [group] is granted, re-checked on every resume. */
@Composable
fun rememberPermissionGranted(group: PermissionGroup): Boolean {
    val context = LocalContext.current
    val granted = remember(group) { mutableStateOf(group.isGranted(context)) }
    LifecycleResumeEffect(group) {
        granted.value = group.isGranted(context)
        onPauseOrDispose { }
    }
    return granted.value
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
