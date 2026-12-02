// Motion - NEXA motion timings, Reduce motion resolution and the snap-only MotionScheme.
package com.asylo.nexa.core.designsystem.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Motion settings. Every infinite animation must check [reduced] and render statically when true.
 *
 * @property pulseMs Queued delivery pulse half-period (alpha 0.5 <-> 1.0, reversing).
 * @property rotationMs Forwarded delivery rotation period (360 degrees, linear).
 * @property criticalPulseMs Critical TTL ring pulse half-period.
 */
@Immutable
data class NexaMotion(
    val reduced: Boolean = false,
    val pulseMs: Int = 1000,
    val rotationMs: Int = 2000,
    val criticalPulseMs: Int = 800,
)

val LocalNexaMotion = staticCompositionLocalOf { NexaMotion() }

/** The in-app "Reduce motion" preference (System / On / Off), stored by the app shell. */
enum class ReducedMotionPreference { System, On, Off }

/** A [MotionScheme] that snaps every spec: used when Reduce motion is on. */
object ReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Pure resolution rule: On always reduces, Off never does, System follows the system
 * animator duration scale (0 = animations off).
 */
fun resolveReducedMotion(preference: ReducedMotionPreference, animatorDurationScale: Float): Boolean =
    when (preference) {
        ReducedMotionPreference.On -> true
        ReducedMotionPreference.Off -> false
        ReducedMotionPreference.System -> animatorDurationScale == 0f
    }

/**
 * Resolves Reduce motion for [preference], tracking `Settings.Global.ANIMATOR_DURATION_SCALE`
 * through a [ContentObserver]. Previews (inspection mode) are always reduced.
 */
@Composable
fun rememberReducedMotion(preference: ReducedMotionPreference = ReducedMotionPreference.System): Boolean {
    if (LocalInspectionMode.current) return true
    val resolver = LocalContext.current.contentResolver
    var scale by remember(resolver) { mutableFloatStateOf(resolver.animatorDurationScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale = resolver.animatorDurationScale()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return resolveReducedMotion(preference, scale)
}

private fun ContentResolver.animatorDurationScale(): Float =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
