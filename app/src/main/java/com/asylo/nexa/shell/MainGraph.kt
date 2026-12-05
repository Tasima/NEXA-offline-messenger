// MainGraph - Signed-in graph: tabs, per-tab Nav3 stacks, GlobalStatusBar, notices and shell effects.
package com.asylo.nexa.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.asylo.nexa.core.designsystem.component.nexaNavigationItemColors
import com.asylo.nexa.core.designsystem.component.statusbar.GlobalStatusBar
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.navigation.NexaRoute
import com.asylo.nexa.core.navigation.PrimerReason
import com.asylo.nexa.core.navigation.TopLevelDestination
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.rememberPermissionGranted
import com.asylo.nexa.core.ui.rememberNow

/** Whether to open the permissions primer automatically after sign-in (pure; tested). */
fun shouldOfferFirstRunPrimer(primerDone: Boolean, nearbyPermissionsGranted: Boolean): Boolean =
    !primerDone && !nearbyPermissionsGranted

/**
 * The signed-in graph, keyed by user ID in [NexaRoot]. Screen ViewModels live in the user's
 * session store (cleared on sign-out); tab stacks and the selected tab survive rotation and
 * process death.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainGraph(
    account: LocalAccount,
    authGate: AuthGateViewModel,
    deps: ShellDependencies,
    modifier: Modifier = Modifier,
) {
    val ghost = account.type == AccountType.GHOST
    val activityOwner = LocalViewModelStoreOwner.current
    val sessionOwner = remember(account.userId, activityOwner) {
        SessionViewModelStoreOwner(
            viewModelStore = authGate.viewModelStoreFor(account.userId),
            host = activityOwner as? HasDefaultViewModelProviderFactory,
        )
    }
    val state = rememberNavigationState()
    val navigator = remember(state) { Navigator(state) }

    // Shell effects: permissions, mesh start, deep link, first-run primer.
    val nearbyGranted = rememberPermissionGranted(PermissionGroup.Nearby)
    val notificationsGranted = rememberPermissionGranted(PermissionGroup.Notifications)
    val statusBarViewModel: StatusBarViewModel = viewModel(
        viewModelStoreOwner = sessionOwner,
        factory = StatusBarViewModel.factory(deps, nearbyGranted, ghost),
    )
    LaunchedEffect(nearbyGranted) { statusBarViewModel.onNearbyPermissionChanged(nearbyGranted) }
    // Session-scoped: the notices are read once per sign-in, and one cut off by a rotation is shown again.
    // A new Ghost whose keys failed also read the keys sentence on GhostSetup's Ready step; the
    // snackbar repeats it on purpose, since that step decides from the stored public key, not from
    // keysReady, so skipping the snackbar could leave a failed key set-up unmentioned.
    val noticeViewModel: ShellNoticeViewModel = viewModel(
        viewModelStoreOwner = sessionOwner,
        factory = ShellNoticeViewModel.factory(account.keysReady, account.userId, deps.uiPreferences),
    )
    MeshAutoStart(nearbyGranted, notificationsGranted, deps.meshController)
    PendingDeepLinkEffect(authGate, navigator, account.userId, deps.peerExists)
    FirstRunPrimerEffect(authGate, deps, navigator, nearbyGranted)

    // One decorated entry list per tab stack; only the start stack and the selected one render.
    val entriesByTab = TopLevelDestination.entries.associateWith { tab ->
        rememberDecoratedNavEntries(
            backStack = state.backStacks.getValue(tab),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(viewModelStoreOwner = sessionOwner),
            ),
            entryProvider = { route -> mainEntry(tab, route, navigator) },
        )
    }
    val entries: List<NavEntry<NexaRoute>> = state.stacksInUse.flatMap { entriesByTab.getValue(it) }
    val metadata = entries.lastOrNull()?.metadata.orEmpty()
    val showStatusBar = RouteMetadata.showStatusBar(metadata) &&
        !(RouteMetadata.collapsesWithIme(metadata) && WindowInsets.isImeVisible)

    val scaffoldState = rememberNavigationSuiteScaffoldState()
    val showNavigation = state.isAtTopLevelRoot
    LaunchedEffect(showNavigation) {
        if (showNavigation) scaffoldState.show() else scaffoldState.hide()
    }

    val colors = NexaTheme.colors
    val itemColors = nexaNavigationItemColors()
    // Material 3 Expressive navigation: short bar on phones, rail on wider windows.
    val suiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
    NavigationSuiteScaffold(
        navigationItems = {
            TopLevelDestination.entries.forEach { tab ->
                val selected = tab == state.topLevel
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { navigator.selectTab(tab) },
                    icon = { NexaIcon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                    label = { Text(stringResource(tab.label)) },
                    navigationSuiteType = suiteType,
                    colors = itemColors,
                )
            }
        },
        modifier = modifier,
        navigationSuiteType = suiteType,
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = colors.surface,
            navigationBarContentColor = colors.onSurfaceMuted,
            navigationRailContainerColor = colors.surface,
            navigationRailContentColor = colors.onSurfaceMuted,
        ),
        containerColor = colors.background,
        contentColor = colors.onSurface,
        state = scaffoldState,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                ShellStatusBar(
                    visible = showStatusBar,
                    viewModel = statusBarViewModel,
                    onClick = { navigator.navigateSingleTop(NexaRoute.ControlPanel) },
                )
                val transitions = rememberNexaNavTransitions()
                NavDisplay(
                    entries = entries,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(if (showStatusBar) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                    transitionSpec = transitions.push,
                    popTransitionSpec = transitions.pop,
                    predictivePopTransitionSpec = transitions.predictivePop,
                    onBack = { navigator.goBack() },
                )
            }
            // The scaffold already consumed the navigation bar's insets, so this sits just above it.
            ShellNoticeHost(viewModel = noticeViewModel, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun ShellStatusBar(visible: Boolean, viewModel: StatusBarViewModel, onClick: () -> Unit) {
    val barState by viewModel.state.collectAsStateWithLifecycle()
    val now by rememberNow()
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(motion.fastSpatialSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec()),
    ) {
        GlobalStatusBar(state = barState, nowMillis = now, onClick = onClick)
    }
}

/**
 * Opens PermissionsPrimer(FirstRun) once per signed-in session when Nearby is missing and the
 * primer was never completed. A pending deep link takes precedence.
 */
@Composable
private fun FirstRunPrimerEffect(
    authGate: AuthGateViewModel,
    deps: ShellDependencies,
    navigator: Navigator,
    nearbyGranted: Boolean,
) {
    var offered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (offered) return@LaunchedEffect
        offered = true
        val primerDone = deps.uiPreferences.permissionsPrimerDone.value
        if (authGate.pendingDeepLink.value == null && shouldOfferFirstRunPrimer(primerDone, nearbyGranted)) {
            // Offered once ever: leaving it by any path must not bring it back on every launch.
            deps.uiPreferences.setPermissionsPrimerDone(true)
            navigator.navigate(NexaRoute.PermissionsPrimer(PrimerReason.FirstRun))
        }
    }
}
