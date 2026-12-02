package com.asylo.nexa.feature.onboarding.permissions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class PermissionsPrimerScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<PermissionsPrimerAction>()
    private val calls = mutableListOf<String>()

    private fun setScreen(state: PermissionsPrimerUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            PermissionsPrimerScreen(
                state = state,
                onAction = { actions += it },
                onRequestNearby = { calls += "nearby" },
                onRequestNotifications = { calls += "notifications" },
                onOpenAppSettings = { calls += "appSettings" },
                onOpenBluetoothSettings = { calls += "bluetooth" },
                onOpenLocationSettings = { calls += "location" },
            )
        }
    }

    @Test
    fun first_visit_asks_in_context_and_allows_skipping() {
        setScreen(PermissionsPrimerUiState(firstRun = true, notifications = PermissionStatus.NotRequested))
        rule.onNodeWithText("NEXA never reads your location", substring = true).assertExists()
        rule.onNodeWithText("Needed").assertExists()
        rule.onNodeWithText("Optional").assertExists()
        rule.onNodeWithText("Asked only when you scan a QR code.").assertExists()
        rule.onAllNodesWithText("Allow").assertCountEquals(2)
        rule.onAllNodesWithText("Allow")[0].performScrollTo().performClick()
        rule.onAllNodesWithText("Allow")[1].performScrollTo().performClick()
        rule.onNodeWithText("Continue").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Continue without nearby").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("nearby", "notifications"), calls)
        assertEquals(
            listOf(PermissionsPrimerAction.ContinueWithoutNearby, PermissionsPrimerAction.Back),
            actions,
        )
    }

    @Test
    fun granted_shows_allowed_and_continues() {
        setScreen(
            PermissionsPrimerUiState(
                firstRun = true,
                nearby = PermissionStatus.Granted,
                notifications = PermissionStatus.Granted,
            ),
        )
        rule.onAllNodesWithText("Allowed").assertCountEquals(2)
        rule.onNodeWithText("Continue without nearby").assertDoesNotExist()
        rule.onNodeWithText("Continue").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf<PermissionsPrimerAction>(PermissionsPrimerAction.Continue), actions)
    }

    @Test
    fun denials_offer_retry_or_settings() {
        setScreen(
            PermissionsPrimerUiState(
                firstRun = false,
                nearby = PermissionStatus.PermanentlyDenied,
                notifications = PermissionStatus.Denied,
            ),
        )
        rule.onNodeWithText("Android won't ask again", substring = true).assertExists()
        rule.onNodeWithText("Open settings").performScrollTo().performClick()
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf("appSettings", "notifications"), calls)
    }

    @Test
    fun radio_gates_open_system_settings() {
        setScreen(
            PermissionsPrimerUiState(
                firstRun = true,
                nearby = PermissionStatus.Granted,
                bluetoothOn = false,
                locationNeeded = true,
                locationOn = false,
            ),
        )
        rule.onNodeWithText("Background notice").assertDoesNotExist() // no runtime grant below API 33
        rule.onNodeWithText("Bluetooth is off").assertExists()
        rule.onNodeWithText("Turn on").performScrollTo().performClick()
        rule.onNodeWithText("Location is off").assertExists()
        rule.onNodeWithText("Settings").performScrollTo().performClick()
        assertEquals(listOf("bluetooth", "location"), calls)
    }
}
