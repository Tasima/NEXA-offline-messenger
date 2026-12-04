package com.asylo.nexa.feature.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.ui.messaging.MeshProblem
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.component.CHAT_COMPOSER_INPUT_TAG
import com.asylo.nexa.feature.chat.component.CHAT_MESH_STRIP_TAG
import com.asylo.nexa.feature.chat.component.CHAT_SEND_TAG
import com.asylo.nexa.feature.chat.info.MESSAGE_INFO_SHEET_TAG
import com.asylo.nexa.feature.chat.info.RELAY_WINDOW_SHEET_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the stateless Chat screen in its key states. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ChatScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<ChatAction>()
    private val navigated = mutableListOf<String>()
    private var sends = 0

    private val peer = PeerHeaderUi(
        peerId = AMARA,
        title = "Amara",
        titleIsFingerprint = false,
        shortFingerprint = "7F3A 9C12 4B8E 0D1F",
        fingerprintHex = "7F3A9C124B8E0D1F" + "00".repeat(24),
        avatarKeyHex = "7F3A9C124B8E0D1F" + "00".repeat(24),
        isGhost = false,
        hasKey = true,
        trust = TrustLevel.Unverified,
        presence = PeerPresenceUi.Connected,
    )

    private val now = System.currentTimeMillis()

    private fun bubble(
        key: String,
        text: String,
        outgoing: Boolean,
        delivery: DeliveryIndicator? = null,
        relayEndsAt: Long? = null,
        failure: SendFailure? = null,
        local: Boolean = false,
    ) = ChatItem.Bubble(key, key, text, outgoing, now - 60_000L, delivery, relayEndsAt, failure, local)

    private fun setScreen(state: ChatUiState, draft: TextFieldState = TextFieldState()) {
        rule.setContent {
            NexaTheme(reducedMotion = true) {
                ChatScreen(
                    state = state,
                    draft = draft,
                    onAction = { actions += it },
                    onSend = { sends++ },
                    navigation = ChatNavigation(
                        onBack = { navigated += "back" },
                        onOpenPeer = { navigated += "peer" },
                        onOpenSafety = { navigated += "safety" },
                        onVerifyPeer = { navigated += "verify" },
                    ),
                )
            }
        }
    }

    @Test
    fun open_mode_states_what_is_not_protected() {
        setScreen(ChatUiState(peer = peer, security = ChatSecurity.Open, isLoading = false))
        rule.onNodeWithText("Amara").assertIsDisplayed()
        rule.onNodeWithContentDescription("Open mode: messages you send aren't encrypted").assertIsDisplayed()
        rule.onNodeWithText("anyone can fake a message from Amara", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Security settings").performClick()
        assertEquals(listOf("safety"), navigated)
        rule.onNodeWithContentDescription("Contact details").performClick()
        assertEquals("peer", navigated.last())
    }

    @Test
    fun encrypted_banner_still_says_incoming_is_not_checked() {
        setScreen(ChatUiState(peer = peer.copy(trust = TrustLevel.Trusted), security = ChatSecurity.Encrypted, isLoading = false))
        rule.onNodeWithText("encrypted for Amara's phone (7F3A 9C12 4B8E 0D1F)", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Messages you receive aren't checked", substring = true).assertIsDisplayed()
    }

    @Test
    fun not_trusted_gate_replaces_the_composer() {
        setScreen(ChatUiState(peer = peer, sendBlock = SendBlock.NotTrusted, isLoading = false))
        rule.onNodeWithText("Trusted-only is on and Amara isn't trusted. Nothing can be sent.").assertIsDisplayed()
        rule.onNodeWithTag(CHAT_COMPOSER_INPUT_TAG).assertDoesNotExist()
        rule.onNodeWithText("Verify & trust").performClick()
        rule.onNodeWithText("Use Open mode").performClick()
        assertEquals(listOf("verify", "safety"), navigated)
    }

    @Test
    fun blocked_gate_offers_unblock() {
        setScreen(ChatUiState(peer = peer, sendBlock = SendBlock.Blocked, isLoading = false))
        rule.onNodeWithText("You blocked this device.").assertIsDisplayed()
        rule.onNodeWithText("Unblock").performClick()
        assertEquals(listOf<ChatAction>(ChatAction.Unblock), actions)
    }

    @Test
    fun no_key_gate_connects() {
        setScreen(ChatUiState(peer = peer.copy(hasKey = false), sendBlock = SendBlock.NoKey, isLoading = false))
        rule.onNodeWithText("No key for Amara yet", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Connect now").performClick()
        assertEquals(listOf<ChatAction>(ChatAction.ConnectNow), actions)
    }

    @Test
    fun queued_bubble_reads_as_one_sentence_with_time_left() {
        val queued = bubble(
            "m1",
            "Yes, north side",
            outgoing = true,
            delivery = DeliveryIndicator.Queued,
            relayEndsAt = now + 42 * 60_000L - 30_000L,
        )
        setScreen(ChatUiState(peer = peer, items = listOf(queued), isLoading = false))
        rule.onNode(hasContentDescription("You, ", substring = true) and hasContentDescription("Queued · retrying, 42 minutes left", substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun failed_local_bubble_says_not_sent_and_retries() {
        val failed = bubble("local-1", "ok", outgoing = true, delivery = DeliveryIndicator.Failed, failure = SendFailure.RECIPIENT_NOT_TRUSTED, local = true)
        setScreen(ChatUiState(peer = peer, items = listOf(failed), isLoading = false))
        val bubbleNode = rule.onNode(hasContentDescription("Not sent · they aren't trusted", substring = true))
        bubbleNode.assertIsDisplayed()
        val node = bubbleNode.fetchSemanticsNode()
        rule.runOnIdle { node.config[SemanticsActions.CustomActions].single { it.label == "Retry" }.action() }
        assertEquals(listOf<ChatAction>(ChatAction.Retry("local-1")), actions)
    }

    @Test
    fun bubble_exposes_copy_retry_and_info_actions() {
        val failed = bubble("local-1", "ok", outgoing = true, delivery = DeliveryIndicator.Failed, failure = SendFailure.UNKNOWN, local = true)
        setScreen(ChatUiState(peer = peer, items = listOf(failed), isLoading = false))
        val node = rule.onNode(hasContentDescription("You, ", substring = true)).fetchSemanticsNode()
        val labels = node.config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Copy", "Retry", "Message info"), labels)
        rule.onNode(hasContentDescription("You, ", substring = true)).performClick()
        assertEquals(listOf<ChatAction>(ChatAction.OpenInfo("local-1")), actions)
    }

    @Test
    fun incoming_bubble_names_the_sender_and_has_no_delivery_state() {
        setScreen(ChatUiState(peer = peer, items = listOf(bubble("in", "Are you at the gate?", outgoing = false)), isLoading = false))
        rule.onNode(hasContentDescription("Amara, ", substring = true) and hasContentDescription("Are you at the gate?", substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun send_is_disabled_until_there_is_text() {
        val draft = TextFieldState()
        setScreen(ChatUiState(peer = peer, isLoading = false), draft)
        rule.onNodeWithTag(CHAT_SEND_TAG).assertIsNotEnabled()
        rule.onNodeWithTag(CHAT_COMPOSER_INPUT_TAG).performTextInput("hello")
        rule.onNodeWithTag(CHAT_SEND_TAG).assertIsEnabled().performClick()
        assertEquals(1, sends)
    }

    @Test
    fun attach_mic_and_relay_chip_are_honest_placeholders() {
        setScreen(ChatUiState(peer = peer, isLoading = false))
        rule.onNodeWithContentDescription("Attach a file").performClick()
        rule.onNodeWithContentDescription("Voice message").performClick()
        rule.onNodeWithContentDescription("Relay window, 1 hour").performClick()
        assertEquals(listOf(ChatAction.Attach, ChatAction.Mic, ChatAction.OpenRelayWindow), actions)
    }

    @Test
    fun relay_window_sheet_shows_custom_timers_as_not_supported() {
        setScreen(ChatUiState(peer = peer, isLoading = false, sheet = ChatSheet.RelayWindow))
        rule.onNodeWithTag(RELAY_WINDOW_SHEET_TAG).assertExists()
        rule.onNodeWithText("Messages don't disappear", substring = true).assertExists()
        listOf("5 minutes", "15 minutes", "24 hours").forEach { option ->
            rule.onNode(hasText(option) and hasText("Not supported yet")).performScrollTo().assertIsNotEnabled()
        }
        rule.onNode(hasText("1 hour") and hasText("Used for every message")).performScrollTo().assertIsSelected()
    }

    @Test
    fun message_info_sheet_is_honest_about_delivery_and_offers_verify() {
        val failed = bubble("local-1", "ok", outgoing = true, delivery = DeliveryIndicator.Failed, failure = SendFailure.RECIPIENT_NOT_TRUSTED, local = true)
        setScreen(ChatUiState(peer = peer, items = listOf(failed), isLoading = false, sheet = ChatSheet.MessageInfo("local-1")))
        rule.onNodeWithTag(MESSAGE_INFO_SHEET_TAG).assertExists()
        rule.onNodeWithText("This message wasn't sent and isn't saved", substring = true).assertExists()
        rule.onNodeWithText("NEXA can't confirm when a message reaches them.").assertDoesNotExist()
        rule.onNodeWithText("Verify").performScrollTo().performClick()
        assertTrue(ChatAction.DismissSheet in actions)
        assertEquals(listOf("verify"), navigated)
    }

    @Test
    fun load_error_offers_retry() {
        setScreen(ChatUiState(peer = peer, isLoading = false, loadError = true))
        rule.onNodeWithText("Couldn't load messages").assertIsDisplayed()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf<ChatAction>(ChatAction.RetryLoad), actions)
    }

    @Test
    fun message_info_for_a_sending_bubble_says_it_is_still_sending() {
        val sending = bubble("local-2", "on my way", outgoing = true, delivery = DeliveryIndicator.Sending, local = true)
        setScreen(ChatUiState(peer = peer, items = listOf(sending), isLoading = false, sheet = ChatSheet.MessageInfo("local-2")))
        rule.onNodeWithText("NEXA is still sending this. Leaving the chat doesn't stop it.").assertExists()
        rule.onNodeWithText("This message wasn't sent", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun mesh_strip_sits_above_the_composer() {
        setScreen(ChatUiState(peer = peer, isLoading = false, meshBanner = MeshProblem.MeshOff))
        rule.onNodeWithTag(CHAT_MESH_STRIP_TAG).assertIsDisplayed()
        rule.onNodeWithText("Mesh off. Messages you send wait on this phone for up to 1 hour", substring = true).assertIsDisplayed()
        rule.onNodeWithTag(CHAT_COMPOSER_INPUT_TAG).assertIsDisplayed()
    }

    @Test
    fun a_relay_android_paused_says_so_and_where_to_restart_it() {
        setScreen(ChatUiState(peer = peer, isLoading = false, meshBanner = MeshProblem.RelayPaused))
        rule.onNodeWithText("Android paused NEXA's relay. Restart it from the Chats tab.", substring = true).assertIsDisplayed()
    }

    @Test
    fun ghost_header_shows_the_whole_fingerprint() {
        val ghost = peer.copy(title = "A1B2 C3D4 E5F6 0718", titleIsFingerprint = true, shortFingerprint = null, isGhost = true)
        setScreen(ChatUiState(peer = ghost, isLoading = false))
        val title = rule.onNodeWithText("A1B2 C3D4 E5F6 0718", useUnmergedTree = true)
        title.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        rule.runOnIdle { title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        // Robolectric's legacy text measurement can't show the wrap itself; check the layout rules:
        // the title may wrap between groups and is never ellipsized.
        val input = layouts.single().layoutInput
        assertEquals(Int.MAX_VALUE, input.maxLines)
        assertTrue(input.softWrap)
        assertFalse(input.overflow == TextOverflow.Ellipsis)
        rule.onNodeWithText("Ghost").assertIsDisplayed()
    }
}
