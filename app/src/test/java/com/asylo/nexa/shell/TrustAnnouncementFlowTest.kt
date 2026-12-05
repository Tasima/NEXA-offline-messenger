package com.asylo.nexa.shell

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.chat.AMARA
import com.asylo.nexa.feature.chat.AMARA_KEY
import com.asylo.nexa.feature.chat.CHAT_SCREEN_TAG
import com.asylo.nexa.feature.chat.peerProfile
import com.asylo.nexa.feature.peers.PEER_DETAIL_CONTENT_TAG
import com.asylo.nexa.testing.FakeFeatureDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Robolectric, end to end through the real NavDisplay (entry lifecycles, dispose under Verify,
 * pop transition): NexaRoot over [FakeFeatureDependencies], signed in, Trusted-only, Amara's key
 * exchanged but not trusted. "<name> is trusted" shows exactly once, on the screen Verify was
 * opened from:
 * - Chat [Verify & trust] -> Verify -> [Codes match: trust]: once, in the chat. This pins what the
 *   chat relies on: Verify's save puts TRUSTED in the catalog before Verify pops, and the chat only
 *   counts as back (resumed) once the pop has settled.
 * - Chat (i) -> PeerDetail -> Verify -> trust: once, on PeerDetail, and not again in the chat.
 * - A Verify opened from the chat and left without trusting doesn't make the chat announce a
 *   later trust given from PeerDetail.
 * - PeerDetail left in another tab's stack (Nearby) doesn't announce a trust given meanwhile from
 *   the chat when the person returns to it.
 * - Chat opened from PeerDetail [Message] -> Verify -> trust: once, in the chat, and not again on
 *   PeerDetail when the person goes back to it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class TrustAnnouncementFlowTest {

    @get:Rule
    val rule = createComposeRule()

    private val session = FakeSessionRepository(SessionState.SignedOut)
    private val features = FakeFeatureDependencies(sessionRepository = session)
    private lateinit var gate: AuthGateViewModel

    /**
     * Signs in with Trusted-only on and opens the chat with Amara (deep link, Chats tab). The link
     * arrives while the session is restoring, like a cold start from the notification: a link that
     * arrives while signed out is dropped.
     */
    private fun openChat() {
        session.session.value = SessionState.Loading
        features.settings.messagingSecurityModeFlow.value = MessagingSecurityMode.REQUIRE_TRUSTED
        features.networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        features.keys.keys[AMARA] = AMARA_KEY
        gate = AuthGateViewModel(session, SavedStateHandle())
        rule.setContent {
            CompositionLocalProvider(LocalFeatureDependencies provides features) { NexaRoot(authGate = gate) }
        }
        openChatFromNotification()
        session.session.value = SessionState.SignedIn(account())
        waitFor(hasText(VERIFY_AND_TRUST))
    }

    /** A notification tap: selects the Chats tab and opens the chat with Amara there. */
    private fun openChatFromNotification() {
        val link = NotificationRoute.intentFor(ApplicationProvider.getApplicationContext(), NotificationTarget.Chat(AMARA))
        DeepLinkHandler.handle(link, gate)
    }

    /** Nearby lists Amara as connected (Nearby permissions granted, link up). */
    private fun amaraConnectedNearby() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(*PermissionGroup.Nearby.permissions().toTypedArray())
        features.networking.connectivity.value =
            ConnectivityState(isAdvertising = true, isDiscovering = true, connectedDeviceIds = setOf(AMARA))
    }

    private fun tab(label: String) = rule.onNode(hasText(label) and isSelectable())

    /** From a tab root: opens Amara's details from her Nearby row. */
    private fun openDetailsFromNearby() {
        rule.waitUntil(TIMEOUT_MS) { count(hasText(NEARBY) and isSelectable()) == 1 }
        tab(NEARBY).performClick()
        waitFor(hasText(AMARA_NAME) and hasClickAction())
        rule.onNode(hasText(AMARA_NAME) and hasClickAction()).performClick()
        waitFor(hasTestTag(PEER_DETAIL_CONTENT_TAG))
        rule.waitForIdle() // PeerDetail is resumed
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun waitFor(matcher: SemanticsMatcher) = rule.waitUntil(TIMEOUT_MS) { count(matcher) > 0 }

    /** Back in the top bar, once only the top screen is left (no transition running). */
    private fun tapBack() {
        rule.waitUntil(TIMEOUT_MS) { count(hasContentDescription(BACK)) == 1 }
        rule.onNodeWithContentDescription(BACK).performClick()
    }

    /** On Verify: waits for the codes, taps [Codes match: trust], waits until Verify has popped. */
    private fun trustOnVerify() {
        waitFor(hasText(CODES_MATCH) and isEnabled())
        rule.onNodeWithText(CODES_MATCH).performScrollTo().performClick()
        rule.waitUntil(TIMEOUT_MS) { count(hasText(CODES_MATCH)) == 0 }
    }

    /** PeerDetail's [Verify] (the chat's own button reads "Verify & trust"). */
    private fun verifyFromPeerDetail() {
        waitFor(hasText(VERIFY) and hasClickAction() and isEnabled())
        rule.onNode(hasText(VERIFY) and hasClickAction()).performScrollTo().performClick()
        trustOnVerify()
    }

    /**
     * How many times "Amara is trusted" newly appears while the clock runs [WATCH_MS] in steps. A
     * Short snackbar lasts 4 s, so one queued behind the first would show within the window; the
     * last one must be gone by its end.
     */
    private fun announcementsShown(): Int {
        rule.mainClock.autoAdvance = false
        var shown = false
        var appearances = 0
        var elapsed = 0L
        while (elapsed < WATCH_MS) {
            val now = count(hasText(ANNOUNCEMENT)) > 0
            if (now && !shown) appearances++
            shown = now
            rule.mainClock.advanceTimeBy(STEP_MS)
            elapsed += STEP_MS
        }
        assertEquals("the announcement is dismissed in time", 0, count(hasText(ANNOUNCEMENT)))
        rule.mainClock.autoAdvance = true
        return appearances
    }

    @Test
    fun verify_and_trust_from_the_chat_is_announced_once_in_the_chat() {
        openChat()
        rule.onNodeWithText(VERIFY_AND_TRUST).performClick()
        trustOnVerify()

        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, announcementsShown())
        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertIsDisplayed()
        assertEquals(PeerVisibility.TRUSTED, features.networking.peerContacts.value.getValue(AMARA).visibility)
    }

    @Test
    fun verify_from_contact_details_is_announced_once_there_and_not_again_in_the_chat() {
        openChat()
        rule.onNodeWithContentDescription(CONTACT_DETAILS).performClick()
        verifyFromPeerDetail()

        rule.onNodeWithTag(PEER_DETAIL_CONTENT_TAG).assertIsDisplayed()
        assertEquals(1, announcementsShown())

        tapBack()
        waitFor(hasTestTag(CHAT_SCREEN_TAG))
        assertEquals(0, announcementsShown())
        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun a_verify_left_without_trusting_does_not_make_the_chat_announce_a_later_trust() {
        openChat()
        rule.onNodeWithText(VERIFY_AND_TRUST).performClick()
        waitFor(hasText(CODES_MATCH) and isEnabled())
        tapBack() // left without trusting
        waitFor(hasText(VERIFY_AND_TRUST))
        rule.waitForIdle() // the pop settles and the chat is resumed

        rule.onNodeWithContentDescription(CONTACT_DETAILS).performClick()
        verifyFromPeerDetail()
        assertEquals(1, announcementsShown())

        tapBack()
        waitFor(hasTestTag(CHAT_SCREEN_TAG))
        assertEquals(0, announcementsShown())
        assertTrue(count(hasTestTag(CHAT_SCREEN_TAG)) > 0)
    }

    @Test
    fun contact_details_left_in_another_tab_do_not_announce_a_trust_given_in_the_chat() {
        amaraConnectedNearby()
        openChat()
        tapBack() // to the Chats root, where the tabs show
        openDetailsFromNearby()

        // A notification opens the chat on the Chats tab; PeerDetail stays in the Nearby stack.
        openChatFromNotification()
        waitFor(hasText(VERIFY_AND_TRUST))
        rule.onNodeWithText(VERIFY_AND_TRUST).performClick()
        trustOnVerify()
        assertEquals(1, announcementsShown())

        tapBack()
        tab(NEARBY).performClick()
        waitFor(hasTestTag(PEER_DETAIL_CONTENT_TAG))
        assertEquals(0, announcementsShown())
        rule.onNodeWithTag(PEER_DETAIL_CONTENT_TAG).assertIsDisplayed()
    }

    @Test
    fun a_chat_opened_from_contact_details_announces_once_and_contact_details_not_again() {
        amaraConnectedNearby()
        openChat()
        tapBack()
        openDetailsFromNearby()

        rule.onNode(hasText(MESSAGE) and hasClickAction()).performScrollTo().performClick()
        waitFor(hasText(VERIFY_AND_TRUST))
        rule.onNodeWithText(VERIFY_AND_TRUST).performClick()
        trustOnVerify()
        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, announcementsShown())

        tapBack()
        waitFor(hasTestTag(PEER_DETAIL_CONTENT_TAG))
        assertEquals(0, announcementsShown())
        rule.onNodeWithTag(PEER_DETAIL_CONTENT_TAG).assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val STEP_MS = 250L
        const val WATCH_MS = 12_000L
        const val VERIFY_AND_TRUST = "Verify & trust"
        const val CODES_MATCH = "Codes match: trust"
        const val VERIFY = "Verify"
        const val CONTACT_DETAILS = "Contact details"
        const val BACK = "Back"
        const val ANNOUNCEMENT = "Amara is trusted"
        const val AMARA_NAME = "Amara"
        const val NEARBY = "Nearby"
        const val MESSAGE = "Message"
    }
}
