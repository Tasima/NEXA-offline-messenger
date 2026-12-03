package com.asylo.nexa.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.util.AccountTag
import com.asylo.nexa.data.session.FakeUiPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the shell's notices appear one after another as short snackbars, and none is lost. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ShellNoticeHostTest {

    @get:Rule
    val rule = createComposeRule()

    private val prefs = FakeUiPrefs()

    private fun securityAndTrustPending() {
        prefs.setSecurityResetNoticeFor(AccountTag.of(USER))
        prefs.setLegacyTrustNoticePending(true)
    }

    @Test
    fun pending_notices_show_one_after_another_and_are_cleared_once_shown() {
        securityAndTrustPending()
        val vm = ShellNoticeViewModel(keysReady = false, userId = USER, uiPreferences = prefs)
        rule.mainClock.autoAdvance = false
        rule.setContent { NexaTheme(reducedMotion = true) { ShellNoticeHost(vm) } }

        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(KEYS).assertExists()
        rule.onNodeWithText(SECURITY).assertDoesNotExist()

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        rule.onNodeWithText(KEYS).assertDoesNotExist()
        rule.onNodeWithText(SECURITY).assertExists()
        assertEquals(AccountTag.of(USER), prefs.securityResetNoticeFor.value)

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        assertNull(prefs.securityResetNoticeFor.value)
        rule.onNodeWithText(TRUST).assertExists()
        assertTrue(prefs.legacyTrustNoticePending.value)

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        rule.onNodeWithText(TRUST).assertDoesNotExist()
        assertFalse(prefs.legacyTrustNoticePending.value)
        assertNull(vm.current.value)
    }

    @Test
    fun a_notice_cut_off_by_a_recreation_is_shown_again_from_the_start() {
        securityAndTrustPending()
        // The session-scoped ViewModel outlives the composition, as it does across a rotation.
        val vm = ShellNoticeViewModel(keysReady = true, userId = USER, uiPreferences = prefs)
        var generation by mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent { NexaTheme(reducedMotion = true) { key(generation) { ShellNoticeHost(vm) } } }

        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(SECURITY).assertExists()
        rule.mainClock.advanceTimeBy(MID_SNACKBAR_MS)

        generation++ // the old host leaves the composition mid-notice and a new one starts
        Snapshot.sendApplyNotifications() // a write from the test thread reaches the next frame
        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(SECURITY).assertExists()
        assertEquals(AccountTag.of(USER), prefs.securityResetNoticeFor.value)

        // Past where the first showing would have ended: the new one runs its full time.
        rule.mainClock.advanceTimeBy(MID_SNACKBAR_MS)
        rule.onNodeWithText(SECURITY).assertExists()
        rule.onNodeWithText(TRUST).assertDoesNotExist()

        // Its 4 s end about 0.5 s after that; then the next notice follows.
        rule.mainClock.advanceTimeBy(PAST_SECOND_END_MS)
        assertNull(prefs.securityResetNoticeFor.value)
        rule.onNodeWithText(SECURITY).assertDoesNotExist()
        rule.onNodeWithText(TRUST).assertExists()
    }

    @Test
    fun a_notice_is_not_marked_shown_while_the_app_is_in_the_background() {
        securityAndTrustPending()
        val vm = ShellNoticeViewModel(keysReady = true, userId = USER, uiPreferences = prefs)
        val owner = TestLifecycleOwner()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                NexaTheme(reducedMotion = true) { ShellNoticeHost(vm) }
            }
        }

        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(SECURITY).assertExists()

        owner.registry.currentState = Lifecycle.State.CREATED
        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS * 2)
        rule.onNodeWithText(SECURITY).assertDoesNotExist()
        assertEquals(ShellNotice.SecurityReset, vm.current.value)
        assertEquals(AccountTag.of(USER), prefs.securityResetNoticeFor.value)

        owner.registry.currentState = Lifecycle.State.RESUMED
        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(SECURITY).assertExists()
        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        assertNull(prefs.securityResetNoticeFor.value)
        rule.onNodeWithText(TRUST).assertExists()
    }

    @Test
    fun nothing_shows_without_a_pending_notice() {
        val vm = ShellNoticeViewModel(keysReady = true, userId = USER, uiPreferences = prefs)
        rule.setContent { NexaTheme(reducedMotion = true) { ShellNoticeHost(vm) } }
        rule.onNodeWithText(KEYS).assertDoesNotExist()
        rule.onNodeWithText(SECURITY).assertDoesNotExist()
        rule.onNodeWithText(TRUST).assertDoesNotExist()
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        const val USER = "user-1"
        const val FRAME_STEP_MS = 500L
        const val MID_SNACKBAR_MS = 3_000L
        const val PAST_SECOND_END_MS = 2_000L

        /** SnackbarDuration.Short (4 s) plus room for the enter and exit animations. */
        const val SHORT_SNACKBAR_MS = 5_000L

        const val KEYS = "Encryption keys couldn't be set up; encrypted chats are unavailable"
        const val SECURITY = "Message security is Open (not encrypted)"
        const val TRUST = "Trust is now set by comparing codes; verify your contacts again"
    }
}
