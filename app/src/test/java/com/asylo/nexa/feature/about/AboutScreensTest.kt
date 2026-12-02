package com.asylo.nexa.feature.about

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: About (signed out / signed in, protection sheet) and Licences. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class AboutScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<AboutAction>()
    private var licensesOpened = 0

    private fun setAbout(state: AboutUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            AboutScreen(
                state = state,
                versionLabel = "NEXA 1.0 (1)",
                onAction = { actions += it },
                onOpenLicenses = { licensesOpened++ },
                onBack = {},
            )
        }
    }

    @Test
    fun signed_out_about_has_version_and_licence_but_no_fingerprint() {
        setAbout(AboutUiState())
        rule.onNodeWithText("NEXA 1.0 (1)").assertIsDisplayed()
        rule.onNodeWithText("Device fingerprint").assertDoesNotExist()
        rule.onNodeWithText("Apache License 2.0").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Open-source licences").performScrollTo().performClick()
        rule.onNodeWithText("How NEXA protects you").performScrollTo().performClick()
        assertEquals(1, licensesOpened)
        assertEquals(listOf<AboutAction>(AboutAction.OpenProtection), actions)
    }

    @Test
    fun signed_in_about_shows_this_phones_fingerprint() {
        setAbout(AboutUiState(ownFingerprint = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158")))
        rule.onNodeWithText("Device fingerprint").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Shared by every account on this phone.").assertExists()
    }

    @Test
    fun protection_sheet_states_the_limits() {
        setAbout(AboutUiState(showProtectionSheet = true))
        rule.onNodeWithText("Open mode sends messages as plain text", substring = true).assertExists()
        rule.onNodeWithText("Incoming messages aren't authenticated", substring = true).assertExists()
        rule.onNodeWithText("There's no forward secrecy", substring = true).assertExists()
        rule.onNodeWithText("There are no delivery receipts", substring = true).assertExists()
    }

    @Test
    fun licence_rows_expand_to_show_details() {
        rule.setContent { NexaTheme(reducedMotion = true) { LicensesScreen(onBack = {}) } }
        rule.onNodeWithText("Licence: ISC License").assertExists()
        rule.onNodeWithText("libsodium").performScrollTo().performClick()
        rule.onNodeWithText("The cryptography library", substring = true).assertExists()
        rule.onNodeWithText("Material Symbols").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun licence_rows_point_to_the_licence_text_and_source() {
        rule.setContent { NexaTheme(reducedMotion = true) { LicensesScreen(onBack = {}) } }
        val list = rule.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Lazysodium for Android"))
        rule.onNodeWithText("Lazysodium for Android").performClick()
        rule.onNodeWithText("Licence text: https://www.mozilla.org/MPL/2.0/").assertExists()
        rule.onNodeWithText("Source code: https://github.com/terl/lazysodium-android").assertExists()
        list.performScrollToNode(hasText("Licence: Android Software Development Kit License"))
        rule.onNodeWithText("Licence: Android Software Development Kit License").assertIsDisplayed()
        rule.onNodeWithText("Google APIs Terms of Service", substring = true).assertDoesNotExist()
    }

    @Test
    fun version_label_comes_from_the_package() {
        val label = ApplicationProvider.getApplicationContext<android.content.Context>().versionLabel()
        assertTrue(label, label.startsWith("NEXA"))
    }
}
