package com.asylo.nexa.feature.onboarding.ghost

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class GhostOnboardingScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<GhostSetupAction>()
    private val calls = mutableListOf<String>()
    private lateinit var backDispatcher: OnBackPressedDispatcher

    private fun setScreen(state: GhostSetupUiState) = rule.setContent {
        backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
        NexaTheme(NexaIdentityMode.Ghost, reducedMotion = true) {
            GhostOnboardingScreen(
                state = state,
                onAction = { actions += it },
                onUseStandard = { calls += "standard" },
                onEnter = { calls += "enter" },
                onBack = { calls += "back" },
            )
        }
    }

    @Test
    fun intro_states_the_limits_and_needs_the_acknowledgement() {
        setScreen(GhostSetupUiState.Intro())
        rule.onNodeWithText("What Ghost can't hide").assertExists()
        rule.onNodeWithText("Incoming messages aren't checked", substring = true).assertExists()
        rule.onNodeWithText("Create Ghost identity").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("I understand").performScrollTo().performClick()
        rule.onNodeWithText("Use a Standard account").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf<GhostSetupAction>(GhostSetupAction.Acknowledge(true)), actions)
        assertEquals(listOf("standard", "back"), calls)
    }

    @Test
    fun intro_does_not_claim_android_backup_copies_ghost_data() {
        // The backup rules leave out the Ghost vault, the message database, the keys and the device ID.
        setScreen(GhostSetupUiState.Intro())
        rule.onNodeWithText("What Ghost can't hide").assertExists()
        rule.onNodeWithText("backup", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun acknowledged_intro_creates() {
        setScreen(GhostSetupUiState.Intro(acknowledged = true))
        rule.onNodeWithText("Create Ghost identity").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf<GhostSetupAction>(GhostSetupAction.Create), actions)
    }

    @Test
    fun a_vault_offers_resume_and_start_new_with_confirmation() {
        setScreen(GhostSetupUiState.Intro(acknowledged = true, resumable = ResumableGhostUi("A1B2 C3D4 E5F6 0718")))
        rule.onNodeWithText("Create Ghost identity").assertDoesNotExist()
        rule.onNodeWithText("Resume Ghost · A1B2 C3D4 E5F6 0718").performScrollTo().performClick()
        rule.onNodeWithText("Start a new Ghost").performScrollTo().performClick()
        assertEquals(listOf(GhostSetupAction.Resume, GhostSetupAction.StartNew), actions)
    }

    @Test
    fun start_new_confirmation_explains_what_happens_to_the_old_ghost() {
        setScreen(GhostSetupUiState.Intro(acknowledged = true, resumable = ResumableGhostUi(null), confirmStartNew = true))
        rule.onNodeWithText("become unreachable", substring = true).assertExists()
        rule.onNodeWithText("Start new").performClick()
        assertEquals(listOf<GhostSetupAction>(GhostSetupAction.ConfirmStartNew), actions)
    }

    @Test
    fun creating_has_no_way_back() {
        setScreen(GhostSetupUiState.Creating)
        rule.onNodeWithText("Creating your Ghost identity…").assertExists()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
        // System Back is swallowed (an unhandled Back would finish the Activity mid-creation).
        rule.runOnIdle {
            assertTrue(backDispatcher.hasEnabledCallbacks())
            backDispatcher.onBackPressed()
        }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun reduced_motion_ring_is_announced_as_busy_not_as_progress() {
        setScreen(GhostSetupUiState.Creating)
        rule.onNodeWithTag(GHOST_CREATING_PROGRESS_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        val determinate = SemanticsMatcher("determinate progress") {
            val info = it.config.getOrElseNullable(SemanticsProperties.ProgressBarRangeInfo) { null }
            info != null && info != ProgressBarRangeInfo.Indeterminate
        }
        // The merged tree is what TalkBack reads; clearAndSetSemantics hides the ring's own 0.75.
        rule.onAllNodes(determinate).assertCountEquals(0)
    }

    @Test
    fun intro_leaves_system_back_to_the_navigator() {
        setScreen(GhostSetupUiState.Intro())
        rule.runOnIdle { assertFalse(backDispatcher.hasEnabledCallbacks()) }
    }

    @Test
    fun a_vault_hint_names_start_new_not_create() {
        setScreen(GhostSetupUiState.Intro(resumable = ResumableGhostUi("A1B2 C3D4 E5F6 0718")))
        rule.onNodeWithText("Tick \"I understand\" to start a new Ghost.", substring = true).performScrollTo().assertExists()
        rule.onNodeWithText("Tick \"I understand\" to create a Ghost.").assertDoesNotExist()
        rule.onNodeWithText("Resume Ghost · A1B2 C3D4 E5F6 0718").performScrollTo().assertIsEnabled()
    }

    @Test
    fun ready_shows_the_fingerprint_and_enters_nexa() {
        setScreen(
            GhostSetupUiState.Ready(
                fingerprint = FingerprintUi("A1B2C3D4E5F607187F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F44"),
                handle = "ghost-0123456789",
            ),
        )
        rule.onNodeWithText("You're a Ghost").assertExists()
        rule.onNodeWithContentDescription("Key fingerprint", substring = true).assertExists()
        rule.onNodeWithText("Older NEXA versions show you as ghost-0123456789.").assertExists()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
        rule.onNodeWithText("Enter NEXA").performScrollTo().performClick()
        assertEquals(listOf("enter"), calls)
    }

    @Test
    fun system_back_on_ready_enters_nexa() {
        setScreen(GhostSetupUiState.Ready(fingerprint = null, handle = "ghost-0123456789"))
        rule.runOnIdle { backDispatcher.onBackPressed() }
        assertEquals(listOf("enter"), calls)
    }

    @Test
    fun ready_without_a_key_says_encrypted_chats_are_unavailable() {
        setScreen(GhostSetupUiState.Ready(fingerprint = null, handle = "ghost-0123456789"))
        rule.onNodeWithText("No key yet").assertExists()
        rule.onNodeWithText("Encryption keys couldn't be set up; encrypted chats are unavailable.").assertExists()
    }

    @Test
    fun errors_offer_retry_and_standard() {
        setScreen(GhostSetupUiState.Error(GhostSetupError.SecureStorageUnavailable))
        rule.onNodeWithText("Ghost mode needs secure storage", substring = true).assertExists()
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        rule.onNodeWithText("Use Standard").performScrollTo().performClick()
        assertEquals(listOf<GhostSetupAction>(GhostSetupAction.TryAgain), actions)
        assertEquals(listOf("standard"), calls)
    }
}
