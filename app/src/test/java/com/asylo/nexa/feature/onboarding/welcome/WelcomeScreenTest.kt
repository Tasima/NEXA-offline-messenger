package com.asylo.nexa.feature.onboarding.welcome

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class WelcomeScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val clicks = mutableListOf<String>()

    private fun setScreen() = rule.setContent {
        NexaTheme(reducedMotion = true) {
            WelcomeScreen(
                onStandard = { clicks += "standard" },
                onGhost = { clicks += "ghost" },
                onSignIn = { clicks += "signIn" },
                onAbout = { clicks += "about" },
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun shows_the_tagline_and_both_modes_as_buttons_with_text() {
        setScreen()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        rule.onNodeWithText("Standard account")
            .assert(isButton)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        rule.onNodeWithText("No name or password. A random identity on this phone.").assert(isButton)
    }

    @Test
    fun every_choice_reaches_its_destination() {
        setScreen()
        rule.onNodeWithText("Standard account").performScrollTo().performClick()
        rule.onNodeWithText("Ghost").performScrollTo().performClick()
        rule.onNodeWithText("I already have an account").performScrollTo().performClick()
        rule.onNodeWithText("About NEXA").performScrollTo().performClick()
        assertEquals(listOf("standard", "ghost", "signIn", "about"), clicks)
    }
}
