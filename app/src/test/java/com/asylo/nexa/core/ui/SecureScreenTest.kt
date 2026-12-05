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
import org.robolectric.util.ReflectionHelpers

/** Reference-counted FLAG_SECURE: the window stays secure until the last request is released. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SecureScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private fun Activity.isSecure(): Boolean =
        window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun newActivity(): Activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    /** What ActivityThread sets before it destroys an Activity for a configuration change. */
    private fun Activity.markChangingConfigurations() =
        ReflectionHelpers.setField(this, "mChangingConfigurations", true)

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
    fun a_recreated_activity_is_counted_separately_from_the_one_it_replaces() {
        // Android destroys the old Activity first (its composition disposes and releases), then
        // creates the new one, whose composition acquires again. NexaRootRecreateTest runs a real
        // recreate; here the old one is not changing configuration, so its release clears.
        val old = newActivity()
        SecureScreen.acquire(old)
        SecureScreen.release(old)
        val recreated = newActivity()
        SecureScreen.acquire(recreated)

        assertTrue(recreated.isSecure())
        assertEquals(1, SecureScreen.requestCount(recreated))
        assertFalse(old.isSecure())
        assertEquals(0, SecureScreen.requestCount(old))
    }

    @Test
    fun a_late_release_of_the_old_activity_never_clears_the_new_one() {
        // Not the platform's order, but per-Activity counts make the result independent of it.
        val old = newActivity()
        SecureScreen.acquire(old)
        val recreated = newActivity()
        SecureScreen.acquire(recreated)
        SecureScreen.release(old)
        SecureScreen.release(old) // an unmatched extra release is ignored

        assertTrue(recreated.isSecure())
        assertEquals(1, SecureScreen.requestCount(recreated))
        assertFalse(old.isSecure())
    }

    @Test
    fun a_release_during_a_configuration_change_keeps_the_flag_on_the_window() {
        // The platform may hand this window to the Activity replacing it: clearing it now would
        // leave it unprotected until the new composition acquires again.
        val old = newActivity()
        SecureScreen.acquire(old)
        old.markChangingConfigurations()
        SecureScreen.release(old)

        assertTrue(old.isSecure())
        assertEquals(0, SecureScreen.requestCount(old))
    }

    @Test
    fun settling_clears_a_flag_nothing_asks_for_and_keeps_a_requested_one() {
        // A window that kept FLAG_SECURE through a configuration change, now with no request
        // (the Ghost session ended during the change).
        val signedOut = newActivity()
        signedOut.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        SecureScreen.settle(signedOut)
        assertFalse(signedOut.isSecure())

        val ghost = newActivity()
        ghost.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        SecureScreen.acquire(ghost)
        SecureScreen.settle(ghost)
        assertTrue(ghost.isSecure())
        assertEquals(1, SecureScreen.requestCount(ghost))
    }

    @Test
    fun only_the_first_settle_of_an_activity_acts() {
        val activity = newActivity()
        SecureScreen.settle(activity)
        // From then on the requests own the state: a later settle never clears.
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        SecureScreen.settle(activity)
        assertTrue(activity.isSecure())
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
