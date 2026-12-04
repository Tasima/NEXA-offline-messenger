// GroupsRoute - Entry point of the Groups placeholder.
package com.asylo.nexa.feature.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Groups placeholder (blueprint 5.19; [GroupsScreen]). Group messaging stays off until NEXA can
 * share a group key safely, so the screen holds no state and has no ViewModel.
 */
@Composable
fun GroupsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupsScreen(onBack = onBack, modifier = modifier)
}
