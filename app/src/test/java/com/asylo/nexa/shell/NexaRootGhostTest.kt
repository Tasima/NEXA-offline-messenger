package com.asylo.nexa.shell

import android.app.Activity
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.ui.SecureScreen
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.conversations.CONVERSATIONS_SCREEN_TAG
import com.asylo.nexa.feature.onboarding.ScriptedSession
import com.asylo.nexa.feature.onboarding.ghost.GhostSetupViewModel
import com.asylo.nexa.testing.FakeFeatureDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Robolectric regression for the Ghost hand-over: onboarding is rendered from one call site, so
 * the sign-in caused by `continueAsGhost` keeps GhostSetup on screen for its Ready step, and the
 * window stays FLAG_SECURE from GhostSetup through Enter NEXA (reference-counted requests).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class NexaRootGhostTest {

    @get:Rule
    val rule = createComposeRule()

    private val session = ScriptedSession(SessionState.SignedOut)
    private val features = FakeFeatureDependencies(sessionRepository = session)
    private lateinit var activity: Activity

    private fun setRoot(): AuthGateViewModel {
        val gate = AuthGateViewModel(session, SavedStateHandle())
        rule.setContent {
            activity = checkNotNull(LocalActivity.current)
            CompositionLocalProvider(LocalFeatureDependencies provides features) { NexaRoot(authGate = gate) }
        }
        return gate
    }

    private fun isSecure(): Boolean =
        activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun createGhost() {
        rule.onNodeWithText("Ghost").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("I understand").performScrollTo().performClick()
        rule.onNodeWithText("Create Ghost identity").performScrollTo().performClick()
        rule.waitForIdle()
        // The fake signs in as a Ghost at once; the Creating step lasts at least MIN_CREATING_MS.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(GhostSetupViewModel.MIN_CREATING_MS + 100))
        rule.waitUntil(TIMEOUT_MS) { rule.onAllNodes(hasText("You're a Ghost")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun ghost_ready_step_survives_the_sign_in_and_enter_nexa_opens_chats() {
        val gate = setRoot()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        assertFalse(isSecure())

        createGhost()

        // Signed in as a Ghost, but onboarding is held: the Ready step (not a new Welcome) shows.
        val state = session.session.value
        assertTrue(state is SessionState.SignedIn && state.account.type == AccountType.GHOST)
        assertTrue(gate.holdOnboarding.value)
        rule.onNodeWithText("You're a Ghost").assertIsDisplayed()
        rule.onNodeWithText("Messages that travel without the internet.").assertDoesNotExist()
        assertEquals(listOf(true), session.ghostCalls)
        // GhostSetup's own request plus the shell's request for the Ghost session.
        assertTrue(isSecure())
        assertEquals(2, SecureScreen.requestCount(activity))

        rule.onNodeWithText("Enter NEXA").performScrollTo().performClick()
        rule.waitForIdle()

        assertFalse(gate.holdOnboarding.value)
        rule.onNodeWithTag(CONVERSATIONS_SCREEN_TAG).assertIsDisplayed()
        rule.onNode(hasText("Chats") and isSelectable()).assertExists()
        // Leaving GhostSetup released only its own request: the Ghost session stays secure.
        assertTrue(isSecure())
        assertEquals(1, SecureScreen.requestCount(activity))
    }

    @Test
    fun ghost_sign_out_clears_screen_security() {
        setRoot()
        createGhost()
        rule.onNodeWithText("Enter NEXA").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(isSecure())

        session.session.value = SessionState.SignedOut
        rule.waitForIdle()

        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        assertFalse(isSecure())
        assertEquals(0, SecureScreen.requestCount(activity))
    }

    @Test
    fun standard_block_screenshots_preference_secures_the_signed_in_graph_only() {
        val standard = FakeFeatureDependencies()
        val standardSession = standard.sessionRepository as FakeSessionRepository
        standard.uiPreferences.setScreenSecurity(true)
        val gate = AuthGateViewModel(standardSession, SavedStateHandle())
        rule.setContent {
            activity = checkNotNull(LocalActivity.current)
            CompositionLocalProvider(LocalFeatureDependencies provides standard) { NexaRoot(authGate = gate) }
        }
        assertFalse(isSecure())

        standardSession.session.value = SessionState.SignedIn(account())
        rule.waitForIdle()
        assertTrue(isSecure())

        standard.uiPreferences.setScreenSecurity(false)
        rule.waitForIdle()
        assertFalse(isSecure())
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
