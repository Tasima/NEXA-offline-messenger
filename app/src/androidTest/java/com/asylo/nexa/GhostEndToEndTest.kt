// GhostEndToEndTest - Welcome -> Ghost -> Chats on a real device, FLAG_SECURE, sign-out from Settings.
package com.asylo.nexa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.statusbar.GLOBAL_STATUS_BAR_TAG
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.di.AppModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Ghost journey through the real UI, data layer and libsodium keys: start signed out, choose
 * Ghost on Welcome, acknowledge, resume the Ghost already on the phone (or create one), Enter NEXA
 * and land on Chats. A Ghost session announces itself in the status bar and keeps the window
 * FLAG_SECURE; signing out of Ghost from Settings returns to Welcome and clears the flag.
 *
 * Nearby radios are not assumed (an emulator has none): the mesh state is never asserted.
 */
@RunWith(AndroidJUnit4::class)
class GhostEndToEndTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun startSignedOut() = TestSession.signOut()

    @After
    fun signOutAgain() = TestSession.signOut()

    @Test
    fun a_ghost_session_is_secure_and_signing_out_of_it_returns_to_welcome() {
        ActivityScenario.launch<MainActivity>(mainActivityIntent()).use { scenario ->
            compose.waitForWelcome()
            assertFalse("Welcome must not block screenshots", scenario.isSecure())

            chooseGhostOnWelcome()
            compose.waitUntil("Ghost setup blocks screenshots", UI_TIMEOUT_MS) { scenario.isSecure() }
            resumeOrCreateGhost()
            enterNexa()

            compose.waitForChats()
            assertTrue(AppModule.sessionRepository.session.value is SessionState.SignedIn)
            compose.waitFor(hasTestTag(GLOBAL_STATUS_BAR_TAG))
            compose.onNode(hasTestTag(GLOBAL_STATUS_BAR_TAG))
                .assert(descriptionStartsWith(string(R.string.status_ghost_marker)))
            assertTrue("A Ghost session blocks screenshots", scenario.isSecure())

            signOutOfGhostFromSettings()

            compose.waitForWelcome()
            assertEquals(SessionState.SignedOut, AppModule.sessionRepository.session.value)
            compose.waitUntil("FLAG_SECURE is cleared after the Ghost signs out", UI_TIMEOUT_MS) {
                !scenario.isSecure()
            }
        }
    }

    private fun chooseGhostOnWelcome() {
        val ghostCard = hasText(string(R.string.onboarding_welcome_ghost_title)) and hasClickAction()
        compose.onNode(ghostCard).performScrollTo().performClick()
    }

    /** Ticks "I understand", then resumes the existing Ghost if it is offered, else creates one. */
    private fun resumeOrCreateGhost() {
        val acknowledge = hasText(string(R.string.ghost_setup_acknowledge)) and isToggleable()
        // "Resume Ghost" or "Resume Ghost · <fingerprint>".
        val resume = hasText(string(R.string.ghost_setup_resume_plain), substring = true) and hasClickAction()
        val create = hasText(string(R.string.ghost_setup_create)) and hasClickAction()
        compose.waitUntil("Ghost intro offers Resume or Create", UI_TIMEOUT_MS) {
            compose.exists(acknowledge) && (compose.exists(resume) || compose.exists(create))
        }

        compose.onNode(acknowledge).performScrollTo().performClick()
        compose.onNode(acknowledge).assertIsOn()

        val action = if (compose.exists(resume)) resume else create
        compose.onNode(action).performScrollTo().assertIsEnabled().performClick()
    }

    /** The Ready step is held on screen after the sign-in until Enter NEXA. */
    private fun enterNexa() {
        val enter = hasText(string(R.string.ghost_setup_enter)) and hasClickAction()
        compose.waitFor(enter)
        compose.onNode(enter).performScrollTo().performClick()
    }

    /** You tab -> Settings -> Sign out of Ghost -> confirm in the dialog. */
    private fun signOutOfGhostFromSettings() {
        compose.openTab(R.string.nav_tab_you)
        val openSettings = hasContentDescription(string(R.string.identity_you_settings)) and hasClickAction()
        compose.waitFor(openSettings)
        compose.onNode(openSettings).performClick()

        val signOut = hasText(string(R.string.settings_sign_out_ghost)) and hasClickAction()
        val signOutRow = signOut and !hasAnyAncestor(isDialog())
        compose.waitFor(signOutRow)
        compose.onNode(signOutRow).performScrollTo().performClick()

        val confirm = signOut and hasAnyAncestor(isDialog())
        compose.waitFor(confirm)
        compose.onNode(confirm).performClick()
    }

    /** The status bar speaks one merged sentence; in Ghost mode it opens with the Ghost marker. */
    private fun descriptionStartsWith(prefix: String) = SemanticsMatcher("content description starts with \"$prefix\"") { node ->
        node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.any { it.startsWith(prefix) }
    }
}
