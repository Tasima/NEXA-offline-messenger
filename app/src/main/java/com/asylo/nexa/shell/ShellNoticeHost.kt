// ShellNoticeHost - Shows the shell's one-time notices as short snackbars over the signed-in graph.
package com.asylo.nexa.shell

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost

/**
 * Shows [viewModel]'s current notice as a short snackbar and reports it shown once it timed out
 * or was dismissed; the next one follows. Only while the screen is at least STARTED: going to the
 * background or leaving the composition (a rotation) cancels the snackbar, and the same notice is
 * shown again from the start afterwards.
 *
 * Place it at the bottom of the content: it pads itself by the insets nobody consumed yet (system
 * navigation bar, cut-outs, the keyboard), so inside NavigationSuiteScaffold it sits just above
 * the navigation bar.
 */
@Composable
fun ShellNoticeHost(viewModel: ShellNoticeViewModel, modifier: Modifier = Modifier) {
    val notice by viewModel.current.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val hostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(notice, started) {
        val showing = notice ?: return@LaunchedEffect
        if (!started) return@LaunchedEffect
        // Returns when the snackbar timed out or was dismissed; a cancellation skips the report.
        hostState.showSnackbar(resources.getString(showing.message), duration = SnackbarDuration.Short)
        viewModel.onAction(ShellNoticeAction.Shown(showing))
    }
    NexaSnackbarHost(
        hostState = hostState,
        modifier = modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        ),
    )
}
