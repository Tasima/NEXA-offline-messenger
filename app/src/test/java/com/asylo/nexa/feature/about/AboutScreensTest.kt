package com.asylo.nexa.feature.about

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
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
                versionLabel = "NEXA 2.0 (2)",
                onAction = { actions += it },
                onOpenLicenses = { licensesOpened++ },
                onBack = {},
            )
        }
    }

    @Test
    fun signed_out_about_has_version_and_licence_but_no_fingerprint() {
        setAbout(AboutUiState())
        rule.onNodeWithText("NEXA 2.0 (2)").assertIsDisplayed()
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
    fun licence_rows_show_the_notice_full_text_button_and_source() {
        rule.setContent { NexaTheme(reducedMotion = true) { LicensesScreen(onBack = {}) } }
        val list = rule.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Lazysodium for Android"))
        rule.onNodeWithText("Lazysodium for Android").performClick()
        rule.onNodeWithText("Copyright (c) Terl Tech Ltd").assertExists()
        rule.onNodeWithText("Read the Mozilla Public License 2.0").assertExists()
        rule.onNodeWithText("Source code: https://github.com/terl/lazysodium-android").assertExists()
        list.performScrollToNode(hasText("Google Play services: Nearby Connections"))
        rule.onNodeWithText("Google Play services: Nearby Connections").performClick()
        list.performScrollToNode(hasText("Licence terms: https://developer.android.com/studio/terms"))
        rule.onNodeWithText("Licence: Android Software Development Kit License").assertExists()
        rule.onNodeWithText("third_party_licenses.txt", substring = true).assertExists()
        rule.onNodeWithText("Google APIs Terms of Service", substring = true).assertDoesNotExist()
    }

    @Test
    fun the_full_apache_licence_opens_from_the_licences_screen() {
        rule.setContent { NexaTheme(reducedMotion = true) { LicensesScreen(onBack = {}) } }
        rule.onNodeWithText("AndroidX and Jetpack Compose").performClick()
        rule.onNodeWithText("Read the Apache License 2.0").performScrollTo().performClick()
        rule.waitForText("Apache License Version 2.0, January 2004 http://www.apache.org/licenses/")
        rule.onNodeWithText("AndroidX and Jetpack Compose: Copyright The Android Open Source Project").assertExists()
        val text = rule.onNode(hasTestTag(LICENCE_TEXT_TAG))
        text.performScrollToNode(hasText("END OF TERMS AND CONDITIONS"))
        rule.onNodeWithText("END OF TERMS AND CONDITIONS").assertIsDisplayed()
    }

    @Test
    fun the_licences_list_only_names_bundled_libraries() {
        rule.setContent { NexaTheme(reducedMotion = true) { LicensesScreen(onBack = {}) } }
        rule.onNodeWithText("AndroidX and Jetpack Compose").performClick()
        rule.onNodeWithText("Security (EncryptedSharedPreferences)", substring = true).assertExists()
        rule.onNodeWithText("View libraries", substring = true).assertDoesNotExist()
        val list = rule.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Gson"))
        list.performScrollToNode(hasText("JSpecify"))
        rule.onNodeWithText("CircleImageView").assertDoesNotExist()
    }

    private fun ComposeTestRule.waitForText(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun version_label_comes_from_the_package() {
        val label = ApplicationProvider.getApplicationContext<android.content.Context>().versionLabel()
        assertEquals("NEXA 2.0 (2)", label)
    }
}
