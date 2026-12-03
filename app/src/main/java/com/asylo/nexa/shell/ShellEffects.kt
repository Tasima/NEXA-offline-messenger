// ShellEffects - MeshAutoStart: a side effect owned by the app shell.
package com.asylo.nexa.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.asylo.nexa.core.domain.repository.MeshController

/**
 * Starts the mesh once the user is signed in (this composable only runs inside the signed-in
 * graph) and Nearby permissions are granted. `ensureStarted()` is idempotent, so re-running on
 * every grant change is safe.
 *
 * Screen security lives in `core/ui/SecureScreen.kt` (reference-counted, shared with GhostSetup);
 * [NexaRoot] owns the shell's request.
 */
@Composable
fun MeshAutoStart(nearbyPermissionsGranted: Boolean, meshController: MeshController) {
    LaunchedEffect(nearbyPermissionsGranted, meshController) {
        if (nearbyPermissionsGranted) meshController.ensureStarted()
    }
}
