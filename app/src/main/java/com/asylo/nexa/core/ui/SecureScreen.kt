// SecureScreen - Reference-counted FLAG_SECURE (no screenshots, recordings or Recents thumbnail).
package com.asylo.nexa.core.ui

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.WeakHashMap

/**
 * Counts open "keep this window secure" requests; pure, so the rules are JVM-tested.
 *
 * Several screens can ask for screen security at once (the shell for a Ghost session, GhostSetup
 * for itself). A plain set/clear lets whichever leaves first clear the flag for the others; a
 * count clears it only when the last request is released.
 */
class SecureScreenCounter {
    var count: Int = 0
        private set

    val isSecure: Boolean get() = count > 0

    /** Returns true when this request turned security on (the first one). */
    fun acquire(): Boolean = ++count == 1

    /** Returns true when this release turned security off (the last one). Extra releases are ignored. */
    fun release(): Boolean {
        if (count == 0) return false
        return --count == 0
    }
}

/**
 * One [SecureScreenCounter] per Activity: a recreated Activity (rotation) starts at zero and the old
 * one's late releases can't clear the new window's flag. Main thread only (Compose effects).
 */
object SecureScreen {

    private val counters = WeakHashMap<Activity, SecureScreenCounter>()

    @MainThread
    fun acquire(activity: Activity) {
        val counter = counters.getOrPut(activity) { SecureScreenCounter() }
        if (counter.acquire()) activity.applySecure(true)
    }

    @MainThread
    fun release(activity: Activity) {
        val counter = counters[activity] ?: return
        if (counter.release()) {
            activity.applySecure(false)
            counters.remove(activity)
        }
    }

    /** Open requests for [activity]; for tests. */
    @VisibleForTesting
    @MainThread
    fun requestCount(activity: Activity): Int = counters[activity]?.count ?: 0

    private fun Activity.applySecure(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!secure)
    }
}

/**
 * Blocks screenshots, screen recording and the Recents thumbnail (API 33+) of the hosting Activity
 * while [enabled] and in composition. Requests are counted per Activity ([SecureScreen]), so the
 * window stays secure until every caller has released it, whatever order they leave in.
 */
@Composable
fun SecureScreenEffect(enabled: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, enabled) {
        if (enabled) SecureScreen.acquire(activity)
        onDispose { if (enabled) SecureScreen.release(activity) }
    }
}
