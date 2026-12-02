// RouteStub - Temporary P4 placeholder body shared by every route entry until P5 replaces it.
package com.asylo.nexa.feature.stub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.component.NotAvailableScreen
import com.asylo.nexa.core.designsystem.icon.NexaIcons

/** Test tag on every stub's root, followed by its title (e.g. "route_stub:Chats"). */
const val ROUTE_STUB_TAG_PREFIX = "route_stub:"

/**
 * Renders [NotAvailableScreen] for a route whose screen is not built yet. Tab roots and the
 * Welcome root pass `onBack = null` (they have no Up affordance), which renders the same body
 * under a top bar without a navigation icon.
 *
 * Delete this file once every route has its real screen (end of P5).
 */
@Composable
fun RouteStub(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
) {
    val body = stringResource(R.string.placeholder_screen_body)
    val tagged = modifier.testTag(ROUTE_STUB_TAG_PREFIX + title)
    if (onBack != null && actions == null) {
        NotAvailableScreen(title = title, body = body, onBack = onBack, modifier = tagged)
        return
    }
    Column(modifier = tagged.fillMaxSize()) {
        NexaTopBar(
            title = title,
            navigation = if (onBack != null) NexaTopBarNavigation.Back else NexaTopBarNavigation.None,
            onNavigate = { onBack?.invoke() },
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = NexaIcons.HourglassBottom,
                title = stringResource(R.string.placeholder_not_available_title),
                body = body,
                action = actions,
            )
        }
    }
}
