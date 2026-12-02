package com.asylo.nexa.feature.safety

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: Safety radios, guard dialogs, Ghost lock, panic copy and Coming soon rows. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SafetyScreenUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(@StringRes id: Int) = context.getString(id)

    private val actions = mutableListOf<SafetyAction>()
    private var verifySomeone = 0

    private fun setSafety(state: SafetyUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            SafetyScreen(
                state = state,
                onAction = { actions += it },
                onBack = {},
                onVerifySomeone = { verifySomeone++ },
            )
        }
    }

    private fun radio(@StringRes title: Int) = rule.onNode(hasText(str(title)) and isSelectable())

    @Test
    fun message_security_radios_reflect_and_change_the_mode() {
        setSafety(SafetyUiState(trustedCount = 1))
        radio(R.string.safety_mode_open).assertIsSelected()
        radio(R.string.safety_mode_trusted).assertIsNotSelected().performClick()
        rule.onNodeWithText("Encrypted. Sends only to people you've verified. You trust 1 person.").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.safety_incoming_note)).assertIsDisplayed()
        assertEquals(listOf<SafetyAction>(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED)), actions)
    }

    @Test
    fun ghost_screenshot_blocking_is_on_and_locked() {
        setSafety(SafetyUiState(isGhost = true, screenSecurity = true, screenSecurityLocked = true))
        rule.onNode(isToggleable()).performScrollTo().assertIsOn().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.safety_block_screenshots_ghost)).assertIsDisplayed()
    }

    @Test
    fun standard_screenshot_toggle_sends_the_new_value() {
        setSafety(SafetyUiState())
        rule.onNode(isToggleable()).performScrollTo().assertIsOff().performClick()
        assertEquals(listOf<SafetyAction>(SafetyAction.SetScreenSecurity(true)), actions)
    }

    @Test
    fun panic_card_is_honest_about_what_it_does_not_do() {
        setSafety(SafetyUiState())
        rule.onNodeWithText(str(R.string.safety_panic_limit)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.safety_panic_step_auto_login)).assertExists()
        rule.onAllNodesWithText(str(R.string.placeholder_soon), useUnmergedTree = true).assertCountEquals(3)
    }

    @Test
    fun standard_panic_card_has_no_ghost_resume_warning() {
        setSafety(SafetyUiState())
        rule.onNodeWithText(str(R.string.safety_panic_ghost_resume)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.safety_soon_app_lock_body)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ghost_panic_says_anyone_with_the_phone_can_resume_it() {
        setSafety(SafetyUiState(isGhost = true, screenSecurity = true, screenSecurityLocked = true))
        rule.onNodeWithText(str(R.string.safety_panic_ghost_resume)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.safety_soon_app_lock_body_ghost)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.safety_soon_app_lock_body)).assertDoesNotExist()

        // TalkBack's click opens the confirm dialog: its text carries the same warning.
        rule.onNodeWithContentDescription(str(R.string.safety_panic_hold))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(str(R.string.safety_panic_confirm_body_ghost)).assertIsDisplayed()
        assertEquals(emptyList<SafetyAction>(), actions)
    }

    @Test
    fun running_panic_replaces_the_hold_button() {
        setSafety(SafetyUiState(panic = PanicState.Running))
        rule.onNodeWithText(str(R.string.safety_panic_running)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.safety_panic_hold)).assertDoesNotExist()
    }

    @Test
    fun no_trusted_contacts_guard_offers_verify_someone() {
        setSafety(SafetyUiState(dialog = SafetyDialog.NoTrustedContacts))
        rule.onNodeWithText(str(R.string.safety_guard_none_body)).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.safety_guard_turn_on_anyway)) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.safety_guard_verify_someone)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf<SafetyAction>(SafetyAction.DismissDialog), actions)
        assertEquals(1, verifySomeone)
    }

    @Test
    fun some_trusted_guard_states_both_counts() {
        setSafety(SafetyUiState(dialog = SafetyDialog.SomeTrusted(trusted = 2, pausedChats = 1)))
        rule.onNodeWithText(
            "You can message 2 trusted contacts. Your chat with 1 other person pauses until you verify them.",
        ).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.safety_guard_turn_on)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf<SafetyAction>(SafetyAction.ConfirmDialog), actions)
    }
}
