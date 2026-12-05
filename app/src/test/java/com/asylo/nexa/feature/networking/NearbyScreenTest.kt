package com.asylo.nexa.feature.networking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.controlpanel.SystemPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the Nearby screen's gates, mesh card and peer rows (Reduce motion on). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class NearbyScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<NearbyAction>()
    private val calls = mutableListOf<String>()
    private val callbacks = NearbyCallbacks(
        onOpenChat = { calls += "chat:$it" },
        onOpenPeer = { calls += "peer:$it" },
        onOpenScanner = { calls += "scanner" },
        onOpenControlPanel = { calls += "control" },
        onShowMyCode = { calls += "code" },
        onFixPermissions = { calls += "fix" },
        onOpenAppSettings = { calls += "settings" },
        onOpenPanel = { calls += "panel:$it" },
    )

    private fun show(state: NearbyUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) { NearbyScreen(state, { actions += it }, callbacks) }
    }

    private fun scrollTo(text: String) = rule.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    private fun label(name: String) = PeerLabelUi(UiText.Raw(name), false, UiText.Raw("7F3A 9C12 4B8E 0D1F"), true, null, false, null)

    @Test
    fun permission_gate_offers_allow_or_settings() {
        var state by mutableStateOf(NearbyUiState(gate = NearbyGate.PermissionsMissing(permanentlyDenied = false)))
        rule.setContent { NexaTheme(reducedMotion = true) { NearbyScreen(state, { actions += it }, callbacks) } }
        rule.onNodeWithText("Allow nearby devices").assertIsDisplayed()
        scrollTo("Allow")
        rule.onNodeWithText("Allow").performClick()
        state = NearbyUiState(gate = NearbyGate.PermissionsMissing(permanentlyDenied = true))
        scrollTo("Open settings")
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(listOf("fix", "settings"), calls)
    }

    @Test
    fun radios_off_gate_links_to_system_panels_and_the_control_panel() {
        show(NearbyUiState(gate = NearbyGate.RadiosOff(wifiOff = true)))
        rule.onNodeWithText("Bluetooth is off").assertIsDisplayed()
        scrollTo("Bluetooth settings")
        rule.onNodeWithText("Bluetooth settings").performClick()
        scrollTo("Wi-Fi settings")
        rule.onNodeWithText("Wi-Fi settings").performClick()
        scrollTo("Connectivity & power")
        rule.onNodeWithText("Connectivity & power").performClick()
        assertEquals(listOf("panel:${SystemPanel.Bluetooth}", "panel:${SystemPanel.Wifi}", "control"), calls)
    }

    @Test
    fun empty_gate_offers_codes_and_the_mesh_card_states_visibility() {
        show(
            NearbyUiState(
                gate = NearbyGate.Empty,
                mesh = MeshCardUi(visibleAs = "Amara", advertising = true, discovering = true, batterySaver = true),
            ),
        )
        rule.onNodeWithText("Visible as “Amara”").assertIsDisplayed()
        rule.onNodeWithText("Discoverable").assertIsDisplayed()
        rule.onNodeWithText("Scanning").assertIsDisplayed()
        rule.onNodeWithText("Battery Saver is on: Android may limit scanning.").assertIsDisplayed()
        scrollTo("Looking for NEXA devices…")
        rule.onNodeWithText("Looking for NEXA devices…").assertIsDisplayed()
        scrollTo("Show my code")
        rule.onNodeWithText("Show my code").performClick()
        scrollTo("Scan a code")
        rule.onNodeWithText("Scan a code").performClick()
        assertEquals(listOf("code", "scanner"), calls)
    }

    @Test
    fun paused_visibility_says_connected_phones_still_see_the_name() {
        show(NearbyUiState(gate = NearbyGate.Empty, mesh = MeshCardUi(advertisingPaused = true, discovering = true)))
        rule.onNodeWithText("New phones nearby can't find you").assertIsDisplayed()
        rule.onNodeWithText("Not discoverable").assertIsDisplayed()
        rule.onNodeWithText("Phones already connected, and any phone you connect to, still see your name.").assertIsDisplayed()
        rule.onNodeWithText("Any NEXA device in range can see this name.").assertDoesNotExist()
    }

    @Test
    fun failed_gate_does_not_promise_queueing() {
        show(NearbyUiState(gate = NearbyGate.Failed))
        scrollTo("Nearby couldn't start")
        rule.onNodeWithText("NEXA couldn't start looking for phones nearby.").assertIsDisplayed()
    }

    @Test
    fun a_relay_android_paused_says_why_and_restarts() {
        show(NearbyUiState(gate = NearbyGate.RelayPaused))
        scrollTo("Relay paused")
        rule.onNodeWithText("Android paused NEXA's relay. Restart to resume.").assertIsDisplayed()
        scrollTo("Restart")
        rule.onNodeWithText("Restart").performClick()
        assertEquals(listOf(NearbyAction.RetryMesh), actions)
    }

    @Test
    fun paused_and_failed_gates_send_their_actions() {
        var state by mutableStateOf(NearbyUiState(gate = NearbyGate.ScanningPaused))
        rule.setContent { NexaTheme(reducedMotion = true) { NearbyScreen(state, { actions += it }, callbacks) } }
        scrollTo("Start scanning")
        rule.onNodeWithText("Start scanning").performClick()
        state = NearbyUiState(gate = NearbyGate.Failed)
        scrollTo("Try again")
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf(NearbyAction.StartScanning, NearbyAction.RetryMesh), actions)
    }

    @Test
    fun rows_offer_message_connect_cancel_and_retry() {
        show(
            NearbyUiState(
                connected = listOf(NearbyPeerUi("e1", "e1", "d1", label("Thandi"), TrustLevel.Trusted)),
                inRange = listOf(NearbyPeerUi("e2", "e2", "d2", label("Ben"), TrustLevel.Unverified)),
                unidentified = listOf(
                    NearbyPeerUi("e3", "e3", null, PeerLabels.unidentified("Pixel 7"), null, ConnectUi.Requesting),
                    NearbyPeerUi("e4", "e4", null, PeerLabels.unidentified("Moto"), null, ConnectUi.Failed),
                ),
            ),
        )
        // Each trailing button names its peer for TalkBack; the visible text stays short.
        scrollTo("Thandi")
        rule.onNodeWithText("Thandi").assertIsDisplayed()
        rule.onNodeWithText("Trusted by you").assertIsDisplayed()
        rule.onNodeWithContentDescription("Message Thandi").assertIsDisplayed()
        rule.onNodeWithText("Message").performClick()
        scrollTo("Connect")
        rule.onNodeWithText("Ben").performClick()
        rule.onNodeWithContentDescription("Connect to Ben").assertIsDisplayed()
        rule.onNodeWithText("Connect").performClick()
        scrollTo("Cancel")
        rule.onNodeWithText("Connecting…").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cancel connecting to Pixel 7").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        scrollTo("Retry")
        rule.onNodeWithText("Couldn't connect").assertIsDisplayed()
        rule.onNodeWithContentDescription("Retry connecting to Moto").assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()

        assertEquals(listOf("chat:d1", "peer:d2"), calls)
        assertEquals(
            listOf(NearbyAction.Connect("e2"), NearbyAction.CancelConnect("e3"), NearbyAction.Connect("e4")),
            actions,
        )
    }

    @Test
    fun blocked_devices_stay_collapsed_until_expanded() {
        var state by mutableStateOf(
            NearbyUiState(blocked = listOf(NearbyPeerUi("e9", "e9", "d9", label("Spam"), TrustLevel.Blocked))),
        )
        rule.setContent { NexaTheme(reducedMotion = true) { NearbyScreen(state, { actions += it }, callbacks) } }
        scrollTo("BLOCKED (1)")
        rule.onNodeWithText("BLOCKED (1)").performClick()
        rule.onNodeWithText("Spam").assertDoesNotExist()
        assertEquals(listOf<NearbyAction>(NearbyAction.ToggleBlocked), actions)

        state = state.copy(blockedExpanded = true)
        scrollTo("Spam")
        rule.onNodeWithText("Spam").performClick()
        assertEquals(listOf("peer:d9"), calls)
    }
}
