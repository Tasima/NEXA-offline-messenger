// NavTransitions - NavDisplay transitions built from MaterialTheme.motionScheme, plus entry metadata.
package com.asylo.nexa.shell

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.scene.Scene
import com.asylo.nexa.core.navigation.NexaRoute

/**
 * Push / pop transitions. Specs come from `MaterialTheme.motionScheme`, so Reduce motion (the
 * snap-only scheme) makes every transition instant. Slides use the container's Start / End
 * direction, which mirrors correctly in RTL.
 */
@Immutable
class NexaNavTransitions(
    val push: AnimatedContentTransitionScope<Scene<NexaRoute>>.() -> ContentTransform,
    val pop: AnimatedContentTransitionScope<Scene<NexaRoute>>.() -> ContentTransform,
    val predictivePop: AnimatedContentTransitionScope<Scene<NexaRoute>>.(Int) -> ContentTransform,
)

@Composable
fun rememberNexaNavTransitions(): NexaNavTransitions {
    val motion = MaterialTheme.motionScheme
    val spatial = motion.defaultSpatialSpec<IntOffset>()
    val effectsIn = motion.defaultEffectsSpec<Float>()
    val effectsOut = motion.fastEffectsSpec<Float>()
    val towardsStart = AnimatedContentTransitionScope.SlideDirection.Start
    val towardsEnd = AnimatedContentTransitionScope.SlideDirection.End
    val pop: AnimatedContentTransitionScope<Scene<NexaRoute>>.() -> ContentTransform = {
        (slideIntoContainer(towardsEnd, spatial) { it / SLIDE_FRACTION } + fadeIn(effectsIn)) togetherWith
            (slideOutOfContainer(towardsEnd, spatial) { it / SLIDE_FRACTION } + fadeOut(effectsOut))
    }
    return NexaNavTransitions(
        push = {
            (slideIntoContainer(towardsStart, spatial) { it / SLIDE_FRACTION } + fadeIn(effectsIn)) togetherWith
                (slideOutOfContainer(towardsStart, spatial) { it / SLIDE_FRACTION } + fadeOut(effectsOut))
        },
        pop = pop,
        predictivePop = { _ -> pop() },
    )
}

/** Slides cover a quarter of the width; the fade carries the rest. */
private const val SLIDE_FRACTION = 4

/** NavEntry metadata keys read by the shell chrome. */
object RouteMetadata {
    const val SHOW_STATUS_BAR = "nexa.showStatusBar"
    const val COLLAPSE_STATUS_BAR_WITH_IME = "nexa.collapseStatusBarWithIme"

    /** The GlobalStatusBar is shown on every signed-in route except the full-bleed camera flows. */
    fun showsStatusBar(route: NexaRoute): Boolean =
        route !is NexaRoute.Scanner && route !is NexaRoute.FindDevice

    fun forMainRoute(route: NexaRoute): Map<String, Any> = mapOf(
        SHOW_STATUS_BAR to showsStatusBar(route),
        COLLAPSE_STATUS_BAR_WITH_IME to (route is NexaRoute.Chat),
    )

    fun showStatusBar(metadata: Map<String, Any>): Boolean = metadata[SHOW_STATUS_BAR] as? Boolean ?: false

    fun collapsesWithIme(metadata: Map<String, Any>): Boolean =
        metadata[COLLAPSE_STATUS_BAR_WITH_IME] as? Boolean ?: false
}
