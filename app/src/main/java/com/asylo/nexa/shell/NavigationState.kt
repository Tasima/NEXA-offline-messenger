// NavigationState - Per-tab back stacks (nav3-recipes "multiple stacks") and the Navigator rules.
package com.asylo.nexa.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.asylo.nexa.core.navigation.NexaRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.core.navigation.ScanResult
import com.asylo.nexa.core.navigation.TopLevelDestination

/**
 * One back stack per tab plus the selected tab. Pure state: the rules live in [Navigator].
 *
 * Only the start tab's stack and the selected tab's stack are rendered ([stacksInUse]), so Back
 * from the root of a non-start tab naturally lands on the start tab.
 */
class NavigationState(
    topLevel: MutableState<TopLevelDestination>,
    val backStacks: Map<TopLevelDestination, MutableList<NexaRoute>>,
) {
    var topLevel: TopLevelDestination by topLevel

    val currentStack: MutableList<NexaRoute> get() = backStacks.getValue(topLevel)

    val currentRoute: NexaRoute get() = currentStack.last()

    /** Tabs whose stacks are rendered, bottom first. */
    val stacksInUse: List<TopLevelDestination>
        get() = if (topLevel == TopLevelDestination.Start) {
            listOf(TopLevelDestination.Start)
        } else {
            listOf(TopLevelDestination.Start, topLevel)
        }

    /** The flattened back stack NavDisplay shows (start stack, then the selected tab's stack). */
    val visibleRoutes: List<NexaRoute> get() = stacksInUse.flatMap { backStacks.getValue(it) }

    /** Whether the current destination is a tab root (the navigation bar is shown only there). */
    val isAtTopLevelRoot: Boolean get() = TopLevelDestination.forRoot(currentRoute) != null
}

/**
 * Navigation rules of the signed-in graph (pure; JVM-tested):
 * - Back pops the selected tab's stack; from the root of Nearby or You it returns to Chats;
 *   from the Chats root it is not handled, so the Activity finishes.
 * - Selecting the selected tab again pops it to its root.
 * - Pushing a route that is already in the selected stack pops back to it instead, so a stack
 *   never holds the same key twice (Nav3 entry keys must be unique).
 */
class Navigator(val state: NavigationState) {

    /** Result of a Verify scan waiting for VerifyPeer to read it (fallback for the results API). */
    var pendingScanResult: ScanResult? by mutableStateOf(null)
        private set

    /** Opens [route]: a tab root selects that tab; anything else is pushed on the selected tab. */
    fun navigate(route: NexaRoute) {
        val tab = TopLevelDestination.forRoot(route)
        if (tab != null) {
            selectTab(tab)
            return
        }
        val stack = state.currentStack
        val existing = stack.indexOf(route)
        if (existing >= 0) popAbove(stack, existing) else stack.add(route)
    }

    /** Status-bar style single-top: does nothing when [route] is already on top. */
    fun navigateSingleTop(route: NexaRoute) {
        if (state.currentRoute != route) navigate(route)
    }

    /** Replaces the top destination (Scanner -> FindDevice, FindDevice -> Chat). */
    fun replaceTop(route: NexaRoute) {
        val stack = state.currentStack
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        navigate(route)
    }

    fun selectTab(tab: TopLevelDestination) {
        if (tab == state.topLevel) popAbove(state.currentStack, 0) else state.topLevel = tab
    }

    /** Opens the chat with [peerId], popping back to it when it is already stacked. */
    fun openChat(peerId: String) = navigate(NexaRoute.Chat(peerId))

    /** Handles Back. Returns false when the app should exit (Chats root). */
    fun goBack(): Boolean {
        val stack = state.currentStack
        return when {
            stack.size > 1 -> {
                stack.removeAt(stack.lastIndex)
                true
            }
            state.topLevel != TopLevelDestination.Start -> {
                // docs/ARCHITECTURE.md, "Navigation 3": Back from the Nearby/You root lands on
                // Conversations itself.
                state.topLevel = TopLevelDestination.Start
                val start = state.currentStack
                while (start.size > 1) start.removeAt(start.lastIndex)
                true
            }
            else -> false
        }
    }

    /** Hands a Verify scan back to VerifyPeer and closes the scanner. */
    fun deliverScanResult(result: ScanResult) {
        pendingScanResult = result
        goBack()
    }

    fun consumeScanResult() {
        pendingScanResult = null
    }

    /**
     * Applies a validated deep link. Chat opens on a synthetic `[Conversations, Chat]` stack in
     * the Chats tab only when [chatAllowed] (the peer is known); otherwise Conversations.
     */
    fun openDeepLink(target: NotificationTarget, chatAllowed: Boolean) {
        val chats = TopLevelDestination.Chats
        val stack = state.backStacks.getValue(chats)
        popAbove(stack, 0)
        state.topLevel = chats
        if (target is NotificationTarget.Chat && chatAllowed) stack.add(NexaRoute.Chat(target.peerId))
    }

    private fun popAbove(stack: MutableList<NexaRoute>, index: Int) {
        while (stack.size > index + 1) stack.removeAt(stack.lastIndex)
    }
}

/** A saveable (process-death safe) back stack of [NexaRoute]s starting at [start]. */
@Composable
fun rememberNexaBackStack(start: NexaRoute): NavBackStack<NexaRoute> =
    rememberSerializable(serializer = NavBackStackSerializer(NexaRoute.serializer())) {
        NavBackStack(start)
    }

/** Saveable per-tab state for the signed-in graph. */
@Composable
fun rememberNavigationState(): NavigationState {
    val topLevel = rememberSaveable { mutableStateOf(TopLevelDestination.Start) }
    val stacks = TopLevelDestination.entries.associateWith { tab -> rememberNexaBackStack(tab.root) }
    // The saveable state objects keep their identity for the whole composition.
    return remember { NavigationState(topLevel, stacks) }
}
