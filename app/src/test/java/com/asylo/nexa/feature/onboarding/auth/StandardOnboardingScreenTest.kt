package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class StandardOnboardingScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<StandardAuthAction>()
    private var state by mutableStateOf(StandardAuthUiState(mode = StandardAuthMode.Create))

    private fun setScreen(initial: StandardAuthUiState) {
        state = initial
        rule.setContent {
            NexaTheme(reducedMotion = true) {
                StandardOnboardingScreen(
                    state = state,
                    username = TextFieldState("amara"),
                    password = TextFieldState(),
                    confirmPassword = TextFieldState(),
                    onAction = { actions += it },
                    onBack = {},
                )
            }
        }
    }

    private fun toggle(label: String) = rule.onNode(isToggleable() and hasText(label))

    @Test
    fun create_mode_shows_confirmation_and_live_availability() {
        setScreen(StandardAuthUiState(mode = StandardAuthMode.Create, usernameStatus = UsernameStatus.Available))
        toggle("Create account")
            .assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        toggle("Sign in").assertIsOff()
        rule.onNodeWithTag(StandardAuthTags.CONFIRM).assertExists()
        rule.onNodeWithText("Available in NEXA on this phone").assertExists()
        rule.onNodeWithText("Forgot password?").assertDoesNotExist()
        rule.onNodeWithTag(StandardAuthTags.SUBMIT).assertIsNotEnabled()

        toggle("Sign in").performClick()
        assertEquals(listOf<StandardAuthAction>(StandardAuthAction.ModeChange(StandardAuthMode.SignIn)), actions)
    }

    @Test
    fun a_taken_name_offers_sign_in_instead() {
        setScreen(StandardAuthUiState(mode = StandardAuthMode.Create, usernameStatus = UsernameStatus.Taken))
        rule.onNodeWithText("Already used on this phone").assertExists()
        rule.onNodeWithText("Sign in instead").performScrollTo().performClick()
        assertEquals(listOf<StandardAuthAction>(StandardAuthAction.ModeChange(StandardAuthMode.SignIn)), actions)
    }

    @Test
    fun sign_in_mode_has_forgot_password_and_field_errors() {
        setScreen(
            StandardAuthUiState(
                mode = StandardAuthMode.SignIn,
                passwordError = UiText.Res(R.string.onboarding_auth_password_wrong),
                canSubmit = true,
            ),
        )
        rule.onNodeWithTag(StandardAuthTags.CONFIRM).assertDoesNotExist()
        rule.onNodeWithText("Wrong password").assertExists()
        rule.onNodeWithTag(StandardAuthTags.SUBMIT).assertIsEnabled().performScrollTo().performClick()
        rule.onNodeWithText("Forgot password?").performScrollTo().performClick()
        rule.onNodeWithText("Stay signed in on this device").performScrollTo().performClick()
        rule.onNodeWithText("Go Ghost: no name, no password").performScrollTo().performClick()
        assertEquals(
            listOf(
                StandardAuthAction.Submit,
                StandardAuthAction.Forgot,
                StandardAuthAction.RememberMe(true),
                StandardAuthAction.GoGhost,
            ),
            actions,
        )
    }

    @Test
    fun forgot_sheet_is_honest_and_offers_both_ways_forward() {
        setScreen(StandardAuthUiState(mode = StandardAuthMode.SignIn, showForgotSheet = true))
        rule.onNodeWithText("Passwords can't be recovered", substring = true).assertExists()
        rule.onNodeWithText("Create a new account").performClick()
        rule.onNodeWithText("Go Ghost").performClick()
        assertEquals(
            listOf(StandardAuthAction.ModeChange(StandardAuthMode.Create), StandardAuthAction.GoGhost),
            actions,
        )
    }
}
