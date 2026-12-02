package com.asylo.nexa.feature.identity.finddevice

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class FindDeviceScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<Any>()

    private fun setScreen(state: FindDeviceUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            FindDeviceScreen(state = state, onAction = { actions += it }, onOpenNearby = { actions += "nearby" })
        }
    }

    private fun state(phase: FindPhase) = FindDeviceUiState(deviceIdPrefix = "3F2A 91C0", phase = phase)

    @Test
    fun connecting_names_the_device_prefix_and_cancels() {
        setScreen(state(FindPhase.Connecting))
        rule.onNodeWithText("Find device").assertIsDisplayed()
        rule.onAllNodesWithText("Device 3F2A 91C0").onFirst().assertIsDisplayed()
        rule.onNodeWithText("Part of the device ID, not a security code").assertIsDisplayed()
        rule.onNodeWithText("Looking for this phone nearby…").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf<Any>(FindDeviceAction.Cancel, FindDeviceAction.Cancel), actions)
    }

    @Test
    fun blocked_offers_unblock() {
        setScreen(state(FindPhase.Blocked))
        rule.onNodeWithText("You blocked this device").assertIsDisplayed()
        rule.onNodeWithText("Unblock").performScrollTo().performClick()
        assertEquals(listOf<Any>(FindDeviceAction.Unblock), actions)
    }

    @Test
    fun not_found_sheet_offers_nearby_and_a_warned_save() {
        setScreen(state(FindPhase.NotFound).copy(sheetVisible = true))
        rule.onNodeWithText(
            "NEXA can only connect to a device it has already identified. Make sure NEXA is open on their " +
                "phone, then tap their name in Nearby.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Not encrypted. Any device claiming this ID could receive it.").assertIsDisplayed()
        rule.onNodeWithText("Save & message anyway").assertIsEnabled().performClick()
        rule.onNodeWithText("Open Nearby").performClick()
        assertEquals(listOf<Any>(FindDeviceAction.MessageAnyway, "nearby"), actions)
    }

    @Test
    fun trusted_only_disables_saving_and_says_why() {
        setScreen(state(FindPhase.NotFound).copy(sheetVisible = true, trustedOnly = true))
        rule.onNodeWithText("Save & message anyway").assertIsNotEnabled()
        rule.onNodeWithText(
            "Trusted-only is on, so NEXA won't send to a device you haven't verified. Meet them in Nearby first.",
        ).assertIsDisplayed()
    }

    @Test
    fun a_known_peer_in_open_mode_is_only_messaged_and_still_warned() {
        setScreen(state(FindPhase.NotFound).copy(sheetVisible = true, knownPeer = true))
        rule.onNodeWithText("Message anyway").assertIsEnabled()
        rule.onNodeWithText("Save & message anyway").assertDoesNotExist()
        rule.onNodeWithText("Not encrypted. Any device claiming this ID could receive it.").assertIsDisplayed()
    }

    @Test
    fun a_known_peer_in_trusted_only_is_only_messaged_without_a_note() {
        setScreen(state(FindPhase.NotFound).copy(sheetVisible = true, knownPeer = true, trustedOnly = true))
        rule.onNodeWithText("Message anyway").assertIsEnabled()
        rule.onNodeWithText("Save & message anyway").assertDoesNotExist()
        rule.onNodeWithText("Not encrypted. Any device claiming this ID could receive it.").assertDoesNotExist()
        rule.onNodeWithText(
            "Trusted-only is on, so NEXA won't send to a device you haven't verified. Meet them in Nearby first.",
        ).assertDoesNotExist()
    }

    @Test
    fun a_dismissed_sheet_leaves_retry_and_options() {
        setScreen(state(FindPhase.NotFound))
        rule.onNodeWithText("Not identified nearby").assertIsDisplayed()
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        rule.onNodeWithText("Other options").performScrollTo().performClick()
        assertEquals(listOf<Any>(FindDeviceAction.Retry, FindDeviceAction.ShowOptions), actions)
    }
}
