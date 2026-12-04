package com.asylo.nexa.feature.conversations

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.feature.chat.AMARA
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.THANDI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the stateless Chats tab in its key states. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ConversationsScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val actions = mutableListOf<ConversationsAction>()
    private val opened = mutableListOf<String>()
    private var backDispatcher: OnBackPressedDispatcher? = null

    private val amara = ConversationRowUi(
        peerId = AMARA,
        title = "Amara Okafor",
        titleIsFingerprint = false,
        shortFingerprint = "7F3A 9C12 4B8E 0D1F",
        fingerprintHex = "7F3A9C124B8E0D1F" + "00".repeat(24),
        isGhost = false,
        preview = "Yes, north side",
        previewOutgoing = true,
        lastDelivery = DeliveryIndicator.Queued,
        lastRelayEndsAt = null,
        timestampMillis = System.currentTimeMillis(),
        presence = PeerPresenceUi.Connected,
        trust = TrustLevel.Trusted,
        lastSeenMillis = 0,
    )
    private val ghost = amara.copy(
        peerId = THANDI,
        title = "A1B2 C3D4 E5F6 0718",
        titleIsFingerprint = true,
        shortFingerprint = null,
        isGhost = true,
        preview = "on my way",
        previewOutgoing = false,
        lastDelivery = null,
        presence = PeerPresenceUi.Unknown,
        trust = TrustLevel.Unverified,
    )

    private fun setScreen(state: ConversationsUiState, query: TextFieldState? = null) {
        val navigation = ConversationsNavigation(
            onOpenChat = { opened += "chat:$it" },
            onOpenPeer = { opened += "peer:$it" },
            onOpenScanner = { opened += "scanner" },
            onOpenNearby = { opened += "nearby" },
            onOpenGroups = { opened += "groups" },
            onFixPermissions = { opened += "permissions" },
            onTurnOnRadios = { opened += "radios" },
        )
        rule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            NexaTheme(reducedMotion = true) {
                ConversationsScreen(
                    state = state,
                    query = query ?: rememberTextFieldState(),
                    onAction = { actions += it },
                    navigation = navigation,
                )
            }
        }
    }

    @Test
    fun rows_show_identity_preview_and_open_chat_or_peer_details() {
        setScreen(ConversationsUiState(isLoading = false, rows = listOf(amara, ghost)))

        rule.onNodeWithText("Amara Okafor").assertIsDisplayed()
        rule.onNodeWithText("Trusted by you").assertIsDisplayed()
        rule.onNodeWithText("You: Yes, north side").assertIsDisplayed()
        // The glyph is never alone: a short caption says what it means.
        rule.onNode(hasText("Amara Okafor") and hasText("Queued")).assertIsDisplayed()
        rule.onNode(hasClickAction() and hasText("Amara Okafor") and hasText("Connected")).assertIsDisplayed()
        rule.onNodeWithText("Ghost").assertIsDisplayed()

        rule.onNode(hasClickAction() and hasText("Amara Okafor")).performClick()
        assertEquals(listOf("chat:$AMARA"), opened)

        val ghostRow = rule.onNode(hasClickAction() and hasText("on my way")).fetchSemanticsNode()
        rule.runOnIdle {
            ghostRow.config[SemanticsActions.CustomActions].single { it.label == "Peer details" }.action()
        }
        assertEquals("peer:$THANDI", opened.last())
    }

    @Test
    fun ghost_fingerprint_title_is_spoken_group_by_group() {
        setScreen(ConversationsUiState(isLoading = false, rows = listOf(ghost)))
        rule.onNode(hasContentDescription("A 1 B 2, C 3 D 4", substring = true), useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun empty_state_offers_find_nearby_and_scan() {
        setScreen(ConversationsUiState(isLoading = false, empty = ConversationsEmpty.NoConversations))
        rule.onNodeWithText("No conversations yet").assertIsDisplayed()
        rule.onNodeWithText("Find nearby").performClick()
        rule.onNodeWithText("Scan QR").performClick()
        assertEquals(listOf("nearby", "scanner"), opened)
    }

    @Test
    fun empty_filter_and_search_explain_themselves() {
        setScreen(
            ConversationsUiState(
                isLoading = false,
                filter = ConversationFilter.Trusted,
                empty = ConversationsEmpty.NothingInFilter(ConversationFilter.Trusted),
            ),
        )
        rule.onNodeWithText("Nothing here").assertIsDisplayed()
        rule.onNodeWithText("Show all chats").performClick()
        assertEquals(ConversationsAction.SelectFilter(ConversationFilter.All), actions.last())
        rule.onNode(hasText("Trusted") and isSelectable()).assertIsSelected()
    }

    @Test
    fun no_search_match_names_the_query() {
        setScreen(ConversationsUiState(isLoading = false, query = "zz", empty = ConversationsEmpty.NoSearchMatch("zz")))
        rule.onNodeWithText("No matches").assertIsDisplayed()
        rule.onNodeWithText("names and key fingerprints", substring = true).assertIsDisplayed()
    }

    @Test
    fun delivered_row_says_sent_directly_not_delivered() {
        setScreen(ConversationsUiState(isLoading = false, rows = listOf(amara.copy(lastDelivery = DeliveryIndicator.Delivered))))
        rule.onNode(hasText("Amara Okafor") and hasText("Sent directly")).assertIsDisplayed()
    }

    @Test
    fun back_clears_the_search_query_first() {
        val query = TextFieldState("zz")
        setScreen(ConversationsUiState(isLoading = false, query = "zz", empty = ConversationsEmpty.NoSearchMatch("zz")), query)
        rule.runOnIdle { backDispatcher!!.onBackPressed() }
        rule.runOnIdle { assertEquals("", query.text.toString()) }
    }

    @Test
    fun mesh_off_banner_promises_only_the_one_hour_window() {
        setScreen(ConversationsUiState(isLoading = false, banner = MeshBanner.MeshOff, empty = ConversationsEmpty.NoConversations))
        rule.onNodeWithText("wait on this phone for up to 1 hour, then NEXA stops retrying", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Open Nearby").performClick()
        assertEquals(listOf("nearby"), opened)
    }

    @Test
    fun relay_paused_banner_says_android_paused_it_and_restarts() {
        setScreen(ConversationsUiState(isLoading = false, banner = MeshBanner.RelayPaused, empty = ConversationsEmpty.NoConversations))
        rule.onNodeWithText("Relay paused").assertIsDisplayed()
        rule.onNodeWithText("Android paused NEXA's relay. Restart to resume.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Restart").performClick()
        assertEquals(listOf<ConversationsAction>(ConversationsAction.RestartMesh), actions)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun mesh_banner_routes_to_the_fix() {
        setScreen(ConversationsUiState(isLoading = false, banner = MeshBanner.NoAccess, empty = ConversationsEmpty.NoConversations))
        rule.onNodeWithText("No access to nearby devices").assertIsDisplayed()
        rule.onNodeWithText("Allow").performClick()
        assertEquals(listOf("permissions"), opened)
    }

    @Test
    fun loading_rows_appear_only_after_a_short_delay() {
        rule.mainClock.autoAdvance = false
        setScreen(ConversationsUiState(isLoading = true))
        rule.onNode(hasContentDescription("Loading chats")).assertDoesNotExist()
        rule.mainClock.advanceTimeBy(400)
        rule.onNode(hasContentDescription("Loading chats")).assertIsDisplayed()
    }

    @Test
    fun load_error_offers_retry() {
        setScreen(ConversationsUiState(isLoading = false, loadError = true))
        rule.onNodeWithText("Couldn't load chats").assertIsDisplayed()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf<ConversationsAction>(ConversationsAction.Retry), actions)
    }

    @Test
    fun filter_chips_and_fab_dispatch_actions() {
        setScreen(ConversationsUiState(isLoading = false, rows = listOf(amara)))
        rule.onNode(hasText("Blocked") and isSelectable()).performClick()
        rule.onNodeWithContentDescription("New chat").performClick()
        assertEquals(
            listOf(ConversationsAction.SelectFilter(ConversationFilter.Blocked), ConversationsAction.OpenNewChat),
            actions,
        )
    }

    @Test
    fun new_chat_sheet_lists_scan_nearby_contacts_and_groups() {
        val contact = ContactRowUi(
            peerId = THANDI,
            title = "Sipho",
            titleIsFingerprint = false,
            shortFingerprint = "1111 2222 3333 4444",
            fingerprintHex = null,
            isGhost = false,
            trust = TrustLevel.Unverified,
            presence = PeerPresenceUi.InRange,
        )
        setScreen(
            ConversationsUiState(
                isLoading = false,
                rows = listOf(amara),
                newChat = NewChatSheetUi(inRangeCount = 2, knownContacts = listOf(contact)),
            ),
        )
        rule.onNodeWithText("Scan a QR code").assertIsDisplayed()
        rule.onNodeWithText("2 devices in range").assertIsDisplayed()
        rule.onNodeWithText("Sipho").performClick()
        assertEquals(listOf("chat:$THANDI"), opened)
        assertTrue(ConversationsAction.DismissNewChat in actions)
    }
}
