package com.asylo.nexa.core.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** Reference-counted FLAG_SECURE: the window stays secure until the last request is released. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SecureScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private fun Activity.isSecure(): Boolean =
        window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun newActivity(): Activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    @Test
    fun counter_turns_on_at_the_first_request_and_off_at_the_last_release() {
        val counter = SecureScreenCounter()
        assertFalse(counter.isSecure)
        assertTrue(counter.acquire())
        assertFalse(counter.acquire())
        assertEquals(2, counter.count)
        assertFalse(counter.release())
        assertTrue(counter.isSecure)
        assertTrue(counter.release())
        assertFalse(counter.isSecure)
        // An unmatched release never goes negative or reports a change.
        assertFalse(counter.release())
        assertEquals(0, counter.count)
    }

    @Test
    fun flag_stays_until_every_request_on_the_activity_is_released() {
        val activity = newActivity()
        SecureScreen.acquire(activity)
        SecureScreen.acquire(activity)
        assertTrue(activity.isSecure())

        SecureScreen.release(activity)
        assertTrue(activity.isSecure())
        SecureScreen.release(activity)
        assertFalse(activity.isSecure())
        assertEquals(0, SecureScreen.requestCount(activity))
    }

    @Test
    fun a_recreated_activity_is_counted_separately_so_late_releases_of_the_old_one_do_not_clear_it() {
        val old = newActivity()
        SecureScreen.acquire(old)
        // Rotation: the new Activity's composition acquires before the old one's disposals run.
        val recreated = newActivity()
        SecureScreen.acquire(recreated)
        SecureScreen.release(old)

        assertTrue(recreated.isSecure())
        assertEquals(1, SecureScreen.requestCount(recreated))
        assertFalse(old.isSecure())
    }

    @Test
    fun effects_release_in_any_order_and_disabled_effects_never_clear_the_flag() {
        var shell by mutableStateOf(true)
        var ghostSetup by mutableStateOf(true)
        var other by mutableStateOf(false)
        lateinit var activity: Activity
        rule.setContent {
            activity = checkNotNull(LocalActivity.current)
            SecureScreenEffect(enabled = shell)
            if (ghostSetup) SecureScreenEffect(enabled = true)
            SecureScreenEffect(enabled = other)
        }
        assertTrue(activity.isSecure())
        assertEquals(2, SecureScreen.requestCount(activity))

        // GhostSetup leaves first (Enter NEXA): the shell's request keeps the window secure.
        ghostSetup = false
        rule.waitForIdle()
        assertTrue(activity.isSecure())
        assertEquals(1, SecureScreen.requestCount(activity))

        // A disabled effect toggling never touches the flag.
        other = true
        rule.waitForIdle()
        other = false
        rule.waitForIdle()
        assertTrue(activity.isSecure())

        shell = false
        rule.waitForIdle()
        assertFalse(activity.isSecure())
        assertEquals(0, SecureScreen.requestCount(activity))
    }
}
