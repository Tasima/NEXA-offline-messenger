package com.asylo.nexa.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.data.session.FakeUiPrefs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the shell's notices appear one after another as short snackbars. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ShellNoticeHostTest {

    @get:Rule
    val rule = createComposeRule()

    private val prefs = FakeUiPrefs()

    @Test
    fun pending_notices_show_one_after_another_and_are_cleared_once_shown() {
        prefs.setSecurityResetNoticePending(true)
        prefs.setLegacyTrustNoticePending(true)
        val vm = ShellNoticeViewModel(keysReady = false, uiPreferences = prefs)
        rule.mainClock.autoAdvance = false
        rule.setContent { NexaTheme(reducedMotion = true) { ShellNoticeHost(vm) } }

        rule.mainClock.advanceTimeBy(FRAME_STEP_MS)
        rule.onNodeWithText(KEYS).assertExists()
        rule.onNodeWithText(SECURITY).assertDoesNotExist()

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        rule.onNodeWithText(KEYS).assertDoesNotExist()
        rule.onNodeWithText(SECURITY).assertExists()
        assertTrue(prefs.securityResetNoticePending.value)

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        assertFalse(prefs.securityResetNoticePending.value)
        rule.onNodeWithText(TRUST).assertExists()
        assertTrue(prefs.legacyTrustNoticePending.value)

        rule.mainClock.advanceTimeBy(SHORT_SNACKBAR_MS)
        rule.onNodeWithText(TRUST).assertDoesNotExist()
        assertFalse(prefs.legacyTrustNoticePending.value)
    }

    @Test
    fun nothing_shows_without_a_pending_notice() {
        val vm = ShellNoticeViewModel(keysReady = true, uiPreferences = prefs)
        rule.setContent { NexaTheme(reducedMotion = true) { ShellNoticeHost(vm) } }
        rule.onNodeWithText(KEYS).assertDoesNotExist()
        rule.onNodeWithText(SECURITY).assertDoesNotExist()
        rule.onNodeWithText(TRUST).assertDoesNotExist()
    }

    private companion object {
        const val FRAME_STEP_MS = 500L

        /** SnackbarDuration.Short (4 s) plus room for the enter and exit animations. */
        const val SHORT_SNACKBAR_MS = 5_000L

        const val KEYS = "Encryption keys couldn't be set up; encrypted chats are unavailable."
        const val SECURITY = "Message security is Open (not encrypted)"
        const val TRUST = "Trust is now set by comparing codes; verify your contacts again"
    }
}
