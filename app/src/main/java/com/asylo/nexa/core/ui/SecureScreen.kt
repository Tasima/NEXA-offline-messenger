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
import androidx.compose.ui.platform.LocalView
import androidx.core.view.OneShotPreDrawListener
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
 *
 * A configuration change never clears the flag: the platform can hand the old Activity's window to
 * the one replacing it, and clearing it on the way out would leave that window unprotected until
 * the new composition asks again. The Recents setting lives on the Activity's task record, which
 * survives the change too. The new Activity settles both itself once its first frame is laid out
 * ([settle]): kept if anything asks for security, cleared if not (for example the Ghost session
 * ended during the change).
 */
object SecureScreen {

    private val counters = WeakHashMap<Activity, SecureScreenCounter>()
    private val settled = WeakHashMap<Activity, Boolean>()

    @MainThread
    fun acquire(activity: Activity) {
        val counter = counters.getOrPut(activity) { SecureScreenCounter() }
        if (counter.acquire()) activity.applySecure(true)
    }

    @MainThread
    fun release(activity: Activity) {
        val counter = counters[activity] ?: return
        if (counter.release()) {
            counters.remove(activity)
            if (!activity.isChangingConfigurations) activity.applySecure(false)
        }
    }

    /**
     * The first call per [activity] clears the flag and re-enables the Recents thumbnail when
     * nothing on it asks for security, so what the Activity it replaced left in place (its last
     * release skipped the clear) never outlives the requests. Never sets anything: acquiring does.
     * Later calls do nothing; from then on [release] keeps the state. Call it once the Activity's
     * first frame has made its requests.
     */
    @MainThread
    fun settle(activity: Activity) {
        if (settled.put(activity, true) == true) return
        if (requestCount(activity) == 0) activity.applySecure(false)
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
 *
 * Before the Activity's first frame is drawn (pre-draw, so after that frame's measure and layout,
 * and every request a subcomposition makes there), it settles what a configuration change left on
 * the window ([SecureScreen.settle]). An Activity that never draws keeps it: the secure side.
 */
@Composable
fun SecureScreenEffect(enabled: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, enabled) {
        if (enabled) SecureScreen.acquire(activity)
        onDispose { if (enabled) SecureScreen.release(activity) }
    }
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val settle = OneShotPreDrawListener.add(view) { SecureScreen.settle(activity) }
        onDispose { settle.removeListener() }
    }
}
