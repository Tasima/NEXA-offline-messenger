package com.asylo.nexa.feature.controlpanel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.PeerLabelUi
import com.asylo.nexa.feature.networking.PeerLabels
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: Connectivity & power sections, toggles and the restart confirmation. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ControlPanelScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<ControlPanelAction>()
    private val calls = mutableListOf<String>()
    private val callbacks = ControlPanelCallbacks(
        onBack = { calls += "back" },
        onOpenPeer = { calls += "peer:$it" },
        onOpenRelayQueue = { calls += "queue" },
        onFixPermissions = { calls += "fix" },
        onOpenPanel = { calls += "panel:$it" },
    )

    private val running = ControlPanelUiState(
        mesh = MeshSummaryUi(MeshPhaseUi.Running, advertising = true, discovering = true, connectedCount = 1, nearbyCount = 5, visibleAs = "Amara"),
        bluetooth = RadioState.On,
        wifi = RadioState.Off,
        connected = listOf(
            ConnectedPeerUi("d1", "d1", "e1", PeerLabelUi(UiText.Raw("Thandi"), false, UiText.Raw("A1B2 C3D4 E5F6 0718"), true, null, false, null)),
            ConnectedPeerUi("endpoint:e2", null, "e2", PeerLabels.unidentified("Pixel 7"), identifying = true),
        ),
        power = PowerCardUi(batteryPercent = 64, profile = PowerUi.Normal),
        queue = QueueSummaryUi(queued = 1, forwarded = 2, carryingForOthers = 3),
    )

    private fun show(state: ControlPanelUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) { ControlPanelScreen(state, { actions += it }, callbacks) }
    }

    private fun scrollTo(text: String) = rule.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    @Test
    fun mesh_card_summarises_and_toggles_the_session_flags() {
        show(running)
        rule.onNodeWithText("Visible · Scanning · 1 connected · 5 nearby").assertIsDisplayed()
        rule.onNodeWithText("Visible as “Amara”").assertIsDisplayed()
        rule.onNode(isToggleable() and hasText("Visible")).assertIsOn().performClick()
        rule.onNode(isToggleable() and hasText("Scanning")).assertIsOn()
        assertEquals(listOf<ControlPanelAction>(ControlPanelAction.SetVisible(false)), actions)
        rule.onNodeWithText(HIDDEN_NOTE).assertDoesNotExist()
    }

    @Test
    fun visible_off_reads_not_discoverable_and_says_what_connected_phones_still_see() {
        show(running.copy(mesh = running.mesh.copy(advertising = false, advertisingPaused = true, visibleAs = null)))
        rule.onNodeWithText("Not discoverable · Scanning · 1 connected · 5 nearby").assertIsDisplayed()
        rule.onNode(isToggleable() and hasText("Visible")).assertIsOff()
        rule.onNodeWithText(HIDDEN_NOTE).assertIsDisplayed()
    }

    @Test
    fun paused_scanning_shows_off_and_missing_access_disables_the_toggles() {
        show(running.copy(mesh = running.mesh.copy(discoveryPaused = true), permissionsMissing = true))
        scrollTo("Allow")
        rule.onNodeWithText("Allow").performClick()
        scrollTo("Scanning")
        rule.onNode(isToggleable() and hasText("Scanning")).assertIsOff().assertIsNotEnabled()
        assertEquals(listOf("fix"), calls)
    }

    @Test
    fun radios_open_system_panels_and_tor_is_marked_not_available() {
        show(running)
        scrollTo("Bluetooth")
        rule.onNodeWithText("Bluetooth").performClick()
        scrollTo("Wi-Fi")
        rule.onNodeWithText("Wi-Fi").performClick()
        scrollTo("Tor")
        rule.onNode(hasText("Tor") and hasText("Soon")).assertIsDisplayed()
        rule.onNodeWithText("Not available in this build. Messages only travel between phones nearby; don't assume Tor protects you.")
            .assertIsDisplayed()
        assertEquals(listOf("panel:${SystemPanel.Bluetooth}", "panel:${SystemPanel.Wifi}"), calls)
    }

    @Test
    fun connected_rows_disconnect_and_open_the_peer() {
        show(running)
        scrollTo("Thandi")
        // TalkBack hears which phone each Disconnect drops.
        rule.onNodeWithContentDescription("Disconnect Thandi").assertExists()
        rule.onNodeWithText("Thandi").performClick()
        scrollTo("Pixel 7")
        rule.onNodeWithText("Exchanging keys…").assertIsDisplayed()
        rule.onNodeWithContentDescription("Disconnect Pixel 7").assertIsDisplayed()
        rule.onAllNodes(hasText("Disconnect"))[1].performClick()
        assertEquals(listOf("peer:d1"), calls)
        assertEquals(listOf<ControlPanelAction>(ControlPanelAction.Disconnect("endpoint:e2")), actions)
    }

    @Test
    fun restart_confirm_dialog_sends_confirm_restart() {
        show(running.copy(confirmRestart = true))
        rule.onNodeWithText("Restart radios?").assertIsDisplayed()
        rule.onNodeWithText("Restart").performClick()
        assertEquals(listOf<ControlPanelAction>(ControlPanelAction.ConfirmRestart), actions)
    }

    @Test
    fun queue_summary_opens_the_relay_queue_and_restart_asks_first() {
        show(running)
        scrollTo("Queued 1 · Forwarded 2")
        rule.onNodeWithText("Queued 1 · Forwarded 2").performClick()
        rule.onNodeWithText("Carrying 3 messages for others").assertIsDisplayed()
        scrollTo("Last contact with a peer: no contact yet")
        rule.onNodeWithText("Last contact with a peer: no contact yet").assertIsDisplayed()
        scrollTo("Restart radios")
        rule.onNodeWithText("Restart radios").performClick()
        assertEquals(listOf("queue"), calls)
        assertEquals(listOf<ControlPanelAction>(ControlPanelAction.RequestRestart), actions)
    }

    private companion object {
        const val HIDDEN_NOTE = "Not discoverable: new phones can't find you. " +
            "Phones already connected, and any phone you connect to, still see your name."
    }
}
