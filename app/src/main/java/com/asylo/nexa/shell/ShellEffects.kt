// ShellEffects - MeshAutoStart: a side effect owned by the app shell.
package com.asylo.nexa.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.asylo.nexa.core.domain.repository.MeshController

/**
 * Starts the mesh once the user is signed in (this composable only runs inside the signed-in
 * graph) and Nearby permissions are granted. `ensureStarted()` is idempotent, so re-running on
 * every grant change is safe. A notification grant (primer, Settings or the system settings,
 * seen on resume) runs it again, so a running messaging service re-posts its notification.
 *
 * Screen security lives in `core/ui/SecureScreen.kt` (reference-counted, shared with GhostSetup);
 * [NexaRoot] owns the shell's request.
 */
@Composable
fun MeshAutoStart(
    nearbyPermissionsGranted: Boolean,
    notificationsGranted: Boolean,
    meshController: MeshController,
) {
    LaunchedEffect(nearbyPermissionsGranted, notificationsGranted, meshController) {
        if (nearbyPermissionsGranted) meshController.ensureStarted()
    }
}
