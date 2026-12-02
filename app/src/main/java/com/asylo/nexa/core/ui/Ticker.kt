// Ticker - A lifecycle-aware wall-clock ticker for relative times and countdowns.
package com.asylo.nexa.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Default tick: relative labels and TTLs only change at minute granularity. */
const val DEFAULT_TICK_MILLIS = 60_000L

/**
 * Current time in millis, refreshed every [intervalMillis] while the lifecycle is STARTED
 * (it stops ticking in the background and refreshes immediately on return). Uses `delay`,
 * never a per-frame clock.
 */
@Composable
fun rememberNow(
    intervalMillis: Long = DEFAULT_TICK_MILLIS,
    clock: () -> Long = System::currentTimeMillis,
): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(initialValue = clock(), lifecycle, intervalMillis) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = clock()
                delay(intervalMillis)
            }
        }
    }
}
