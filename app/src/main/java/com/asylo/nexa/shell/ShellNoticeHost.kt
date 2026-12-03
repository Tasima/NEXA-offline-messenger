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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.ui.ObserveAsEvents
import kotlinx.coroutines.launch

/**
 * Collects [viewModel]'s notices and shows each one as a short snackbar; the host queues them, so
 * several notices follow one another. Place it at the bottom of the content: it pads itself by the
 * insets nobody consumed yet (system navigation bar, cut-outs, the keyboard), so inside
 * NavigationSuiteScaffold it sits just above the navigation bar.
 */
@Composable
fun ShellNoticeHost(viewModel: ShellNoticeViewModel, modifier: Modifier = Modifier) {
    val hostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    ObserveAsEvents(viewModel.notices) { notice ->
        scope.launch {
            hostState.showSnackbar(resources.getString(notice.message), duration = SnackbarDuration.Short)
            viewModel.onAction(ShellNoticeAction.Shown(notice))
        }
    }
    NexaSnackbarHost(
        hostState = hostState,
        modifier = modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        ),
    )
}
