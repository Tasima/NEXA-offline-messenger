package com.asylo.nexa.feature.identity.profile

import android.graphics.Bitmap
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.IdenticonKeyHex
import com.asylo.nexa.core.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ProfileScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val calls = mutableListOf<Any>()

    private fun setProfile(state: ProfileEditUiState, mode: NexaIdentityMode = NexaIdentityMode.Standard) =
        rule.setContent {
            NexaTheme(identityMode = mode, reducedMotion = true) {
                ProfileEditScreen(
                    state = state,
                    fields = ProfileEditFields(TextFieldState("amara"), TextFieldState("Amara"), TextFieldState("")),
                    onAction = { calls += it },
                    onPickPhoto = { calls += "photo" },
                    onChangePassword = { calls += "password" },
                )
            }
        }

    private fun setPassword(state: ChangePasswordUiState, mode: NexaIdentityMode = NexaIdentityMode.Standard) =
        rule.setContent {
            NexaTheme(identityMode = mode, reducedMotion = true) {
                ChangePasswordScreen(
                    state = state,
                    fields = ChangePasswordFields(TextFieldState(), TextFieldState(), TextFieldState()),
                    onAction = { calls += it },
                    onBack = { calls += "back" },
                )
            }
        }

    private val loaded = ProfileEditUiState(loading = false)

    @Test
    fun save_stays_off_until_something_changed() {
        setProfile(loaded)
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithText("Your photo stays on this phone. Peers never receive it.").assertIsDisplayed()
        rule.onNodeWithText("Your name is sent in plain text to any NEXA device in range.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun a_valid_change_can_be_saved() {
        setProfile(loaded.copy(dirty = true, usernameStatus = UsernameStatus.Available))
        rule.onNodeWithText("Available on this phone").assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(listOf<Any>(ProfileEditAction.Save), calls)
    }

    @Test
    fun field_errors_are_shown_in_words() {
        setProfile(loaded.copy(dirty = true, usernameStatus = UsernameStatus.Taken, nameReserved = true))
        rule.onNodeWithText("Another account on this phone uses this name").assertIsDisplayed()
        rule.onNodeWithText("A name can't start with \"ghost-\": peers would see you as a Ghost.")
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun photo_password_and_back_reach_their_handlers() {
        setProfile(loaded)
        rule.onNodeWithText("Change photo").performClick()
        rule.onNodeWithText("Change password").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf<Any>("photo", "password", ProfileEditAction.Back), calls)
    }

    @Test
    fun discard_dialog_confirms_or_keeps_editing() {
        setProfile(loaded.copy(dirty = true, showDiscardDialog = true))
        rule.onNodeWithText("Discard changes?").assertIsDisplayed()
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("Discard").performClick()
        assertEquals(listOf<Any>(ProfileEditAction.DismissDiscard, ProfileEditAction.ConfirmDiscard), calls)
    }

    @Test
    fun ghost_is_told_the_profile_does_not_apply_and_what_peers_still_see() {
        setProfile(ProfileEditUiState(loading = false, isGhost = true), NexaIdentityMode.Ghost)
        rule.onNodeWithText("Not part of Ghost mode").assertIsDisplayed()
        rule.onNodeWithText("Not available yet").assertDoesNotExist()
        rule.onNodeWithText(
            "A Ghost identity has no name, photo or password, so there's nothing to edit here. Nearby devices " +
                "still see this phone's device ID and key, the same as your other accounts on this phone.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Username").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf<Any>(ProfileEditAction.Back), calls)
    }

    @Test
    fun change_password_shows_the_no_recovery_copy_and_field_errors() {
        setPassword(
            ChangePasswordUiState(
                currentError = UiText.Res(R.string.identity_password_incorrect),
                confirmError = UiText.Res(R.string.identity_password_mismatch),
            ),
        )
        rule.onNodeWithText("Passwords can't be recovered; there is no server.").assertIsDisplayed()
        rule.onNodeWithText("That isn't your current password").assertIsDisplayed()
        rule.onNodeWithText("At least 6 characters").assertIsDisplayed()
        rule.onNodeWithText("The passwords don't match").assertIsDisplayed()
        rule.onAllNodesWithText("Change password").assertCountEquals(2) // title and the submit button
    }

    @Test
    fun change_password_submits_and_goes_back() {
        setPassword(ChangePasswordUiState())
        rule.onNodeWithText("Confirm new password").assertIsDisplayed()
        rule.onNode(hasText("Change password") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf<Any>(ChangePasswordAction.Submit, "back"), calls)
    }

    private fun recordedAvatarKeys(): List<String> = rule
        .onAllNodes(SemanticsMatcher.keyIsDefined(IdenticonKeyHex), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { it.config[IdenticonKeyHex] }

    @Test
    fun without_a_photo_the_avatar_is_the_accounts_identicon() {
        setProfile(loaded.copy(avatarKeyHex = KEY_HEX))
        assertEquals(listOf(KEY_HEX), recordedAvatarKeys())
    }

    @Test
    fun a_photo_is_kept_instead_of_the_identicon() {
        val photo = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap()
        setProfile(loaded.copy(avatarKeyHex = KEY_HEX, photo = photo))
        assertEquals(emptyList<String>(), recordedAvatarKeys())
    }

    @Test
    fun ghost_has_no_password_screen() {
        setPassword(ChangePasswordUiState(isGhost = true), NexaIdentityMode.Ghost)
        rule.onNodeWithText("Not part of Ghost mode").assertIsDisplayed()
        rule.onNodeWithText("A Ghost identity has no password, so there's nothing to change here.").assertIsDisplayed()
        rule.onNodeWithText("Current password").assertDoesNotExist()
    }

    private companion object {
        const val KEY_HEX = "0a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9"
    }
}
