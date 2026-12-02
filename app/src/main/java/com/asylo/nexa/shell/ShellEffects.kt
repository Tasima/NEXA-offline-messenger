// ShellEffects - MeshAutoStart and ScreenSecurityEffect: side effects owned by the app shell.
package com.asylo.nexa.shell

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.asylo.nexa.core.domain.repository.MeshController

/**
 * Starts the mesh once the user is signed in (this composable only runs inside the signed-in
 * graph) and Nearby permissions are granted. `ensureStarted()` is idempotent, so re-running on
 * every grant change is safe.
 */
@Composable
fun MeshAutoStart(nearbyPermissionsGranted: Boolean, meshController: MeshController) {
    LaunchedEffect(nearbyPermissionsGranted, meshController) {
        if (nearbyPermissionsGranted) meshController.ensureStarted()
    }
}

/**
 * Blocks screenshots, screen recording and the Recents thumbnail while [enabled] (always for
 * Ghost, or when the Standard user turned on "Block screenshots"). Undone when disabled or when
 * the composable leaves (sign-out).
 */
@Composable
fun ScreenSecurityEffect(enabled: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, enabled) {
        applyScreenSecurity(activity, enabled)
        onDispose { applyScreenSecurity(activity, false) }
    }
}

private fun applyScreenSecurity(activity: Activity, secure: Boolean) {
    if (secure) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        activity.setRecentsScreenshotEnabled(!secure)
    }
}
