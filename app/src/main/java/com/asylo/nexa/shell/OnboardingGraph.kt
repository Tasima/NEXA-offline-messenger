// OnboardingGraph - Signed-out Navigation 3 graph: Welcome, StandardAuth, GhostSetup, About, Licences.
package com.asylo.nexa.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.navigation.AuthMode
import com.asylo.nexa.core.navigation.NexaRoute
import com.asylo.nexa.feature.about.AboutRoute
import com.asylo.nexa.feature.about.LicensesRoute
import com.asylo.nexa.feature.onboarding.auth.StandardAuthRoute
import com.asylo.nexa.feature.onboarding.ghost.GhostSetupRoute
import com.asylo.nexa.feature.onboarding.welcome.WelcomeRoute

/**
 * Back-stack rules of the signed-out graph (single stack rooted at Welcome). Pushing a route that
 * is already stacked pops back to it, so keys stay unique.
 */
class OnboardingNavigator(private val backStack: MutableList<NexaRoute>) {

    fun navigate(route: NexaRoute) {
        val existing = backStack.indexOf(route)
        if (existing >= 0) popAbove(existing) else backStack.add(route)
    }

    /** Pops one destination; returns false at Welcome (the Activity then finishes). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    /** GhostSetup's Back: always returns to Welcome. */
    fun backToWelcome() = popAbove(0)

    /** Replaces everything above Welcome with [route]. */
    fun resetAboveWelcome(route: NexaRoute) {
        popAbove(0)
        navigate(route)
    }

    private fun popAbove(index: Int) {
        while (backStack.size > index + 1) backStack.removeAt(backStack.lastIndex)
    }
}

/** The signed-out graph. The session switch to SignedIn replaces it with [MainGraph]. */
@Composable
fun OnboardingGraph(authGate: AuthGateViewModel, modifier: Modifier = Modifier) {
    val backStack = rememberNexaBackStack(NexaRoute.Welcome)
    val navigator = remember(backStack) { OnboardingNavigator(backStack) }
    val transitions = rememberNexaNavTransitions()
    // Signed-out ViewModels live in a store the gate clears at sign-in (never the Activity store).
    val activityOwner = LocalViewModelStoreOwner.current
    val onboardingOwner = remember(activityOwner) {
        SessionViewModelStoreOwner(authGate.onboardingStore, activityOwner as? HasDefaultViewModelProviderFactory)
    }
    NavDisplay(
        backStack = backStack,
        modifier = modifier
            .fillMaxSize()
            .background(NexaTheme.colors.background),
        onBack = { navigator.back() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(viewModelStoreOwner = onboardingOwner),
        ),
        transitionSpec = transitions.push,
        popTransitionSpec = transitions.pop,
        predictivePopTransitionSpec = transitions.predictivePop,
        entryProvider = { route ->
            NavEntry(route, metadata = mapOf(RouteMetadata.SHOW_STATUS_BAR to false)) { key ->
                OnboardingRouteContent(key, navigator, authGate)
            }
        },
    )
}

@Composable
private fun OnboardingRouteContent(route: NexaRoute, navigator: OnboardingNavigator, authGate: AuthGateViewModel) {
    val back: () -> Unit = { navigator.back() }
    when (route) {
        NexaRoute.Welcome -> WelcomeRoute(
            onStandard = { navigator.navigate(NexaRoute.StandardAuth(AuthMode.Create)) },
            onGhost = { navigator.navigate(NexaRoute.GhostSetup) },
            onSignIn = { navigator.navigate(NexaRoute.StandardAuth(AuthMode.SignIn)) },
            onAbout = { navigator.navigate(NexaRoute.About) },
        )
        is NexaRoute.StandardAuth -> StandardAuthRoute(
            startInCreateMode = route.mode == AuthMode.Create,
            onBack = back,
            onGoGhost = { navigator.navigate(NexaRoute.GhostSetup) },
        )
        NexaRoute.GhostSetup -> GhostSetupRoute(
            onBack = { navigator.backToWelcome() },
            onUseStandard = { navigator.resetAboveWelcome(NexaRoute.StandardAuth(AuthMode.Create)) },
            onCreateStarted = authGate::holdOnboarding,
            onEnter = authGate::releaseOnboarding,
        )
        NexaRoute.About -> AboutRoute(onBack = back, onOpenLicenses = { navigator.navigate(NexaRoute.Licenses) })
        NexaRoute.Licenses -> LicensesRoute(onBack = back)
        // Signed-in routes never belong here (e.g. a stale restored stack): drop them.
        else -> LaunchedEffect(route) { navigator.backToWelcome() }
    }
}
