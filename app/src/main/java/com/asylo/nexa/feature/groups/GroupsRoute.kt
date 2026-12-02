// GroupsRoute - Entry point of the Groups placeholder.
package com.asylo.nexa.feature.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Groups placeholder (blueprint 5.19; `GroupsScreen.kt`). Group messaging stays off.
 *
 * P5 builds:
 * - NotAvailableBanner: "Group messaging isn't available yet. Groups need a safe way to share a
 *   key with every member. Until NEXA can do that, groups stay off rather than send messages
 *   people can't read."
 * - Disabled [Create group] whose reason is announced.
 * - Delete the legacy `GroupActivity` (at P6 with the other Activities).
 */
@Composable
fun GroupsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_groups), onBack = onBack, modifier = modifier)
}
