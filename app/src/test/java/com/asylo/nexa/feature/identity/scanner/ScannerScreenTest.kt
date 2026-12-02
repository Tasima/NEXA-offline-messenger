package com.asylo.nexa.feature.identity.scanner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ScannerScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun setScreen(
        access: CameraAccess,
        state: ScannerUiState = ScannerUiState(),
        torchAvailable: Boolean = true,
        forVerification: Boolean = false,
    ) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            ScannerScreen(
                state = state,
                access = access,
                torchAvailable = torchAvailable,
                onAction = { calls += it.toString() },
                onClose = { calls += "close" },
                onAllowCamera = { calls += "allow" },
                onOpenSettings = { calls += "settings" },
                onShowMyCode = { calls += "myCode" },
                forVerification = forVerification,
                cameraPreview = { Box(Modifier.fillMaxSize().testTag(CAMERA)) },
            )
        }
    }

    @Test
    fun granted_shows_the_camera_hint_torch_and_close() {
        setScreen(CameraAccess.Granted)
        rule.onNodeWithTag(CAMERA).assertExists()
        rule.onNodeWithText("Scan a NEXA code").assertIsDisplayed()
        rule.onNodeWithText("Point at the QR code on their phone").assertIsDisplayed()
        rule.onNodeWithContentDescription("Turn on flashlight").performClick()
        rule.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf(ScannerAction.ToggleTorch.toString(), "close"), calls)
    }

    @Test
    fun torch_label_follows_its_state_and_hides_without_a_flash() {
        setScreen(CameraAccess.Granted, ScannerUiState(torchOn = true))
        rule.onNodeWithContentDescription("Turn off flashlight").assertIsDisplayed()
    }

    @Test
    fun no_flash_means_no_torch_button() {
        setScreen(CameraAccess.Granted, torchAvailable = false)
        rule.onNodeWithContentDescription("Turn on flashlight").assertDoesNotExist()
    }

    @Test
    fun scan_results_are_spoken_in_the_hint() {
        setScreen(CameraAccess.Granted, ScannerUiState(status = ScanStatus.NotNexa, armed = false))
        rule.onNodeWithText("Not a NEXA code").assertIsDisplayed()
    }

    @Test
    fun own_code_and_verification_hints() {
        setScreen(CameraAccess.Granted, ScannerUiState(status = ScanStatus.OwnCode), forVerification = true)
        rule.onNodeWithText("That's your own code. Scan the code on their phone.").assertIsDisplayed()
    }

    @Test
    fun verification_hint_mentions_the_device_id() {
        setScreen(CameraAccess.Granted, forVerification = true)
        rule.onNodeWithText("Point at the QR code on their phone to check their device ID").assertIsDisplayed()
    }

    @Test
    fun not_requested_asks_for_the_camera_without_opening_it() {
        setScreen(CameraAccess.NotRequested)
        rule.onNodeWithTag(CAMERA).assertDoesNotExist()
        rule.onNodeWithContentDescription("Turn on flashlight").assertDoesNotExist()
        rule.onNodeWithText("Allow the camera to scan codes").assertIsDisplayed()
        rule.onNodeWithText("Allow camera").performClick()
        rule.onNodeWithText("Show my code").performClick()
        assertEquals(listOf("allow", "myCode"), calls)
    }

    @Test
    fun permanently_denied_points_to_settings() {
        setScreen(CameraAccess.PermanentlyDenied)
        rule.onNodeWithText("Allow camera").assertDoesNotExist()
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(listOf("settings"), calls)
    }

    @Test
    fun no_camera_suggests_showing_the_own_code() {
        setScreen(CameraAccess.NoCamera)
        rule.onNodeWithText("No camera on this phone").assertIsDisplayed()
        rule.onNodeWithText("Ask them to scan your code instead.").assertIsDisplayed()
        rule.onNodeWithText("Allow camera").assertDoesNotExist()
        rule.onNodeWithText("Show my code").performClick()
        assertEquals(listOf("myCode"), calls)
    }

    private companion object {
        const val CAMERA = "camera"
    }
}
