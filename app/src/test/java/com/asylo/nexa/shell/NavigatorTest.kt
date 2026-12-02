package com.asylo.nexa.shell

import androidx.compose.runtime.mutableStateOf
import com.asylo.nexa.core.navigation.NexaRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.core.navigation.ScanPurpose
import com.asylo.nexa.core.navigation.ScanResult
import com.asylo.nexa.core.navigation.TopLevelDestination
import com.asylo.nexa.core.navigation.TopLevelDestination.Chats
import com.asylo.nexa.core.navigation.TopLevelDestination.Nearby
import com.asylo.nexa.core.navigation.TopLevelDestination.You
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure back-stack rules of the signed-in graph. */
class NavigatorTest {

    private val state = NavigationState(
        topLevel = mutableStateOf(TopLevelDestination.Start),
        backStacks = TopLevelDestination.entries.associateWith { mutableListOf(it.root) },
    )
    private val navigator = Navigator(state)

    private fun stack(tab: TopLevelDestination) = state.backStacks.getValue(tab).toList()

    @Test
    fun starts_on_chats_root_and_back_exits() {
        assertEquals(Chats, state.topLevel)
        assertEquals(listOf(NexaRoute.Conversations), state.visibleRoutes)
        assertTrue(state.isAtTopLevelRoot)
        assertFalse(navigator.goBack())
    }

    @Test
    fun back_from_nearby_or_you_root_returns_to_chats() {
        navigator.selectTab(Nearby)
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.Nearby), state.visibleRoutes)
        assertTrue(navigator.goBack())
        assertEquals(Chats, state.topLevel)

        navigator.selectTab(You)
        assertTrue(navigator.goBack())
        assertEquals(Chats, state.topLevel)
        assertFalse(navigator.goBack())
    }

    @Test
    fun back_from_nearby_root_lands_on_conversations_even_with_a_deep_chats_stack() {
        navigator.navigate(NexaRoute.Chat("peer-a"))
        navigator.selectTab(Nearby)
        assertTrue(navigator.goBack())
        assertEquals(Chats, state.topLevel)
        assertEquals(NexaRoute.Conversations, state.currentRoute)
        assertEquals(listOf<NexaRoute>(NexaRoute.Conversations), stack(Chats))
    }

    @Test
    fun back_pops_within_a_tab_before_leaving_it() {
        navigator.selectTab(You)
        navigator.navigate(NexaRoute.Settings)
        navigator.navigate(NexaRoute.Safety)
        assertFalse(state.isAtTopLevelRoot)
        assertTrue(navigator.goBack())
        assertEquals(NexaRoute.Settings, state.currentRoute)
        assertTrue(navigator.goBack())
        assertEquals(NexaRoute.You, state.currentRoute)
        assertTrue(navigator.goBack())
        assertEquals(Chats, state.topLevel)
    }

    @Test
    fun each_tab_keeps_its_own_stack() {
        navigator.openChat("a")
        navigator.selectTab(You)
        navigator.navigate(NexaRoute.Settings)
        navigator.selectTab(Chats)
        assertEquals(NexaRoute.Chat("a"), state.currentRoute)
        navigator.selectTab(You)
        assertEquals(NexaRoute.Settings, state.currentRoute)
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.Chat("a"), NexaRoute.You, NexaRoute.Settings), state.visibleRoutes)
    }

    @Test
    fun reselecting_the_current_tab_pops_to_its_root() {
        navigator.selectTab(Nearby)
        navigator.navigate(NexaRoute.ControlPanel)
        navigator.navigate(NexaRoute.RelayQueue)
        navigator.selectTab(Nearby)
        assertEquals(listOf(NexaRoute.Nearby), stack(Nearby))
        assertEquals(Nearby, state.topLevel)
    }

    @Test
    fun navigating_to_a_tab_root_selects_the_tab() {
        navigator.navigate(NexaRoute.You)
        assertEquals(You, state.topLevel)
        assertEquals(listOf(NexaRoute.Conversations), stack(Chats))
    }

    @Test
    fun single_top_does_not_duplicate_the_top_destination() {
        navigator.navigateSingleTop(NexaRoute.ControlPanel)
        navigator.navigateSingleTop(NexaRoute.ControlPanel)
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.ControlPanel), stack(Chats))
    }

    @Test
    fun pushing_a_stacked_route_pops_back_to_it_so_keys_stay_unique() {
        navigator.openChat("a")
        navigator.navigate(NexaRoute.PeerDetail("a"))
        navigator.navigate(NexaRoute.VerifyPeer("a"))
        navigator.openChat("a") // PeerDetail "Message" with Chat(a) already stacked
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.Chat("a")), stack(Chats))

        navigator.navigateSingleTop(NexaRoute.ControlPanel)
        navigator.navigate(NexaRoute.RelayQueue)
        navigator.navigateSingleTop(NexaRoute.ControlPanel) // status-bar tap below RelayQueue
        assertEquals(NexaRoute.ControlPanel, state.currentRoute)
        assertEquals(stack(Chats).distinct(), stack(Chats))
    }

    @Test
    fun scanner_is_replaced_by_find_device_and_find_device_by_chat() {
        navigator.navigate(NexaRoute.Scanner(ScanPurpose.Connect))
        navigator.replaceTop(NexaRoute.FindDevice("d"))
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.FindDevice("d")), stack(Chats))
        navigator.replaceTop(NexaRoute.Chat("d"))
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.Chat("d")), stack(Chats))
        navigator.goBack()
        assertEquals(NexaRoute.Conversations, state.currentRoute)
    }

    @Test
    fun verify_scan_result_is_handed_back_and_the_scanner_closes() {
        navigator.navigate(NexaRoute.VerifyPeer("p"))
        navigator.navigate(NexaRoute.Scanner(ScanPurpose.Verify, "p"))
        navigator.deliverScanResult(ScanResult(verifyPeerId = "p", deviceId = "p"))
        assertEquals(NexaRoute.VerifyPeer("p"), state.currentRoute)
        assertEquals(ScanResult("p", "p"), navigator.pendingScanResult)
        assertTrue(navigator.pendingScanResult!!.matches)
        navigator.consumeScanResult()
        assertNull(navigator.pendingScanResult)
    }

    @Test
    fun deep_link_builds_a_synthetic_chats_stack() {
        navigator.selectTab(You)
        navigator.navigate(NexaRoute.Settings)
        navigator.openDeepLink(NotificationTarget.Chat("p"), chatAllowed = true)
        assertEquals(Chats, state.topLevel)
        assertEquals(listOf(NexaRoute.Conversations, NexaRoute.Chat("p")), state.visibleRoutes)
        assertTrue(navigator.goBack())
        assertEquals(NexaRoute.Conversations, state.currentRoute)
    }

    @Test
    fun deep_link_to_an_unknown_peer_lands_on_conversations() {
        navigator.openChat("old")
        navigator.openDeepLink(NotificationTarget.Chat("p"), chatAllowed = false)
        assertEquals(listOf(NexaRoute.Conversations), state.visibleRoutes)
        navigator.openDeepLink(NotificationTarget.Conversations, chatAllowed = true)
        assertEquals(listOf(NexaRoute.Conversations), state.visibleRoutes)
    }

    @Test
    fun status_bar_metadata_hides_it_only_on_camera_flows() {
        assertFalse(RouteMetadata.showsStatusBar(NexaRoute.Scanner(ScanPurpose.Connect)))
        assertFalse(RouteMetadata.showsStatusBar(NexaRoute.FindDevice("d")))
        listOf(NexaRoute.Conversations, NexaRoute.Chat("a"), NexaRoute.ControlPanel, NexaRoute.Settings)
            .forEach { assertTrue(RouteMetadata.showsStatusBar(it)) }
        assertTrue(RouteMetadata.collapsesWithIme(RouteMetadata.forMainRoute(NexaRoute.Chat("a"))))
        assertFalse(RouteMetadata.collapsesWithIme(RouteMetadata.forMainRoute(NexaRoute.Conversations)))
    }

    @Test
    fun first_run_primer_rule() {
        assertTrue(shouldOfferFirstRunPrimer(primerDone = false, nearbyPermissionsGranted = false))
        assertFalse(shouldOfferFirstRunPrimer(primerDone = true, nearbyPermissionsGranted = false))
        assertFalse(shouldOfferFirstRunPrimer(primerDone = false, nearbyPermissionsGranted = true))
    }

    @Test
    fun onboarding_navigator_rules() {
        val backStack = mutableListOf<NexaRoute>(NexaRoute.Welcome)
        val onboarding = OnboardingNavigator(backStack)
        assertFalse(onboarding.back())
        onboarding.navigate(NexaRoute.StandardAuth(com.asylo.nexa.core.navigation.AuthMode.SignIn))
        onboarding.navigate(NexaRoute.GhostSetup)
        onboarding.backToWelcome()
        assertEquals(listOf(NexaRoute.Welcome), backStack)
        onboarding.navigate(NexaRoute.About)
        onboarding.navigate(NexaRoute.Licenses)
        onboarding.navigate(NexaRoute.About)
        assertEquals(listOf(NexaRoute.Welcome, NexaRoute.About), backStack)
    }
}
