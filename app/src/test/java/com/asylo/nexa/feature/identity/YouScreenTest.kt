package com.asylo.nexa.feature.identity

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class YouScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<YouAction>()
    private val opened = mutableListOf<String>()
    private val navigation = YouNavigation(
        onOpenSettings = { opened += "settings" },
        onOpenScanner = { opened += "scanner" },
        onOpenProfileEdit = { opened += "profile" },
        onOpenControlPanel = { opened += "control" },
        onOpenSafety = { opened += "safety" },
        onOpenGroups = { opened += "groups" },
        onOpenAbout = { opened += "about" },
    )
    private val fingerprint = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158")

    private fun setScreen(state: YouUiState, mode: NexaIdentityMode = NexaIdentityMode.Standard) = rule.setContent {
        NexaTheme(identityMode = mode, reducedMotion = true) {
            YouScreen(state = state, onAction = { actions += it }, navigation = navigation, onFingerprintCopied = {})
        }
    }

    private fun standard(
        qr: QrUi = QrUi.Ready(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap()),
    ) = YouUiState(
        loading = false,
        signedIn = true,
        displayName = "Amara Okafor",
        username = "amara",
        fingerprint = fingerprint,
        qr = qr,
    )

    @Test
    fun standard_card_shows_name_mode_fingerprint_note_and_the_honest_qr_copy() {
        setScreen(standard())
        rule.onNodeWithText("Amara Okafor").assertIsDisplayed()
        rule.onNodeWithText("@amara").assertIsDisplayed()
        rule.onNodeWithText("Standard").assertIsDisplayed()
        rule.onNodeWithText("Device fingerprint").assertIsDisplayed()
        rule.onNodeWithText("Shared by every account on this phone").assertIsDisplayed()
        rule.onNodeWithContentDescription("QR code with your device ID").assertExists()
        rule.onNodeWithText(
            "Scan to connect. Contains only your device ID. It doesn't verify you; compare codes for that.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun scan_and_share_buttons_act() {
        setScreen(standard())
        rule.onNodeWithText("Share").performScrollTo().performClick()
        rule.onNodeWithText("Scan a code").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(listOf<YouAction>(YouAction.Share), actions)
        assertEquals(listOf("scanner", "settings"), opened)
    }

    @Test
    fun ghost_has_no_name_share_or_edit_profile() {
        setScreen(standard().copy(isGhost = true, displayName = null, username = null), NexaIdentityMode.Ghost)
        rule.onAllNodesWithText("Ghost").assertCountEquals(2) // title and mode chip
        rule.onNodeWithText("Share").assertDoesNotExist()
        rule.onNodeWithText("Edit profile").assertDoesNotExist()
        rule.onNodeWithText("Connectivity & power").performScrollTo().performClick()
        assertEquals(listOf("control"), opened)
    }

    @Test
    fun without_an_account_there_is_no_mode_chip_share_or_edit_profile() {
        setScreen(standard().copy(signedIn = false, displayName = null, username = null))
        rule.onNodeWithText("Standard").assertDoesNotExist()
        rule.onNodeWithText("Ghost").assertDoesNotExist()
        rule.onNodeWithText("Share").assertDoesNotExist()
        rule.onNodeWithText("Edit profile").assertDoesNotExist()
        rule.onNodeWithText("Scan a code").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun missing_key_offers_set_up() {
        setScreen(standard().copy(fingerprint = null, keyMissing = true))
        rule.onNodeWithText("This phone has no key yet").assertIsDisplayed()
        rule.onNodeWithText("Shared by every account on this phone").assertDoesNotExist()
        rule.onNodeWithText("Set up keys").performScrollTo().performClick()
        assertEquals(listOf<YouAction>(YouAction.SetUpKeys), actions)
    }

    @Test
    fun qr_error_offers_retry_and_disables_share() {
        setScreen(standard(qr = QrUi.Error))
        rule.onNodeWithText("Couldn't make your code").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Share").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf<YouAction>(YouAction.RetryQr), actions)
    }

    @Test
    fun identity_rows_navigate() {
        setScreen(standard())
        listOf("Edit profile", "Connectivity & power", "Safety", "Groups", "About").forEach {
            rule.onNodeWithText(it).performScrollTo().performClick()
        }
        assertEquals(listOf("profile", "control", "safety", "groups", "about"), opened)
    }
}
