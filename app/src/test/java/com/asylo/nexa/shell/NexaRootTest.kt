package com.asylo.nexa.shell

import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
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
import com.asylo.nexa.core.designsystem.component.statusbar.GLOBAL_STATUS_BAR_TAG
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.chat.CHAT_SCREEN_TAG
import com.asylo.nexa.feature.chat.peerProfile
import com.asylo.nexa.feature.controlpanel.CONTROL_PANEL_SCREEN_TAG
import com.asylo.nexa.feature.conversations.CONVERSATIONS_SCREEN_TAG
import com.asylo.nexa.feature.networking.NEARBY_SCREEN_TAG
import com.asylo.nexa.testing.FakeFeatureDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric: NexaRoot over [FakeFeatureDependencies] swaps graphs, draws the signed-in chrome
 * and renders the real routes (no AppModule, no libsodium).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class NexaRootTest {

    @get:Rule
    val rule = createComposeRule()

    private val session = FakeSessionRepository(SessionState.SignedOut)
    private val features = FakeFeatureDependencies(sessionRepository = session)
    private val peer = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"

    private fun chats() = rule.onNodeWithTag(CONVERSATIONS_SCREEN_TAG)
    private fun tab(label: String) = rule.onNode(hasText(label) and isSelectable())

    private fun setRoot(): AuthGateViewModel {
        val gate = AuthGateViewModel(session, SavedStateHandle())
        rule.setContent {
            CompositionLocalProvider(LocalFeatureDependencies provides features) { NexaRoot(authGate = gate) }
        }
        return gate
    }

    private fun signIn() {
        session.session.value = SessionState.SignedIn(account())
        rule.waitForIdle()
    }

    @Test
    fun signed_out_shows_welcome_without_status_bar_and_opens_about() {
        setRoot()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertDoesNotExist()

        rule.onNodeWithText("About NEXA").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("How NEXA protects you").assertExists()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertDoesNotExist()
    }

    @Test
    fun signed_in_shows_the_chats_tab_with_status_bar_and_navigation() {
        setRoot()
        signIn()

        chats().assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertIsDisplayed()
        tab("Chats").assertIsSelected()
        tab("Nearby").assertIsNotSelected()
        tab("You").assertIsNotSelected()
        // Robolectric grants no runtime permissions, so MeshAutoStart must not start the mesh.
        assertEquals(0, features.mesh.ensureStartedCalls)
    }

    @Test
    fun tabs_switch_and_the_status_bar_opens_the_control_panel() {
        setRoot()
        signIn()

        tab("Nearby").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(NEARBY_SCREEN_TAG).assertIsDisplayed()
        tab("Nearby").assertIsSelected()

        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(CONTROL_PANEL_SCREEN_TAG).assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertIsDisplayed()
    }

    @Test
    fun every_tab_root_and_the_settings_safety_and_control_panel_routes_render_over_fakes() {
        setRoot()
        signIn()
        chats().assertIsDisplayed()

        tab("Nearby").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(NEARBY_SCREEN_TAG).assertIsDisplayed()

        tab("You").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Your code").assertExists()

        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("@amara").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Safety").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Not encrypted. Relays can read your messages.").assertExists()

        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(CONTROL_PANEL_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun sign_out_returns_to_welcome() {
        session.session.value = SessionState.SignedIn(account())
        setRoot()
        chats().assertIsDisplayed()
        session.session.value = SessionState.SignedOut
        rule.waitForIdle()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
    }

    @Test
    fun pending_deep_link_applies_only_after_sign_in() {
        // Cold start from the notification: the link arrives while the session is still restoring.
        session.session.value = SessionState.Loading
        features.networking.setPeers(peerProfile(peer, "Amara"))
        val gate = setRoot()
        val intent = NotificationRoute.intentFor(ApplicationProvider.getApplicationContext(), NotificationTarget.Chat(peer))
        DeepLinkHandler.handle(intent, gate)
        rule.waitForIdle()
        chats().assertDoesNotExist()
        assertEquals(NotificationTarget.Chat(peer), gate.pendingDeepLink.value)

        signIn()
        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertIsDisplayed()
        assertNull(gate.pendingDeepLink.value)
    }

    @Test
    fun deep_link_while_signed_out_is_dropped_and_never_reaches_the_next_sign_in() {
        features.networking.setPeers(peerProfile(peer, "Amara"))
        val gate = setRoot()
        val intent = NotificationRoute.intentFor(ApplicationProvider.getApplicationContext(), NotificationTarget.Chat(peer))
        DeepLinkHandler.handle(intent, gate)
        rule.waitForIdle()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        assertNull(gate.pendingDeepLink.value)

        signIn()
        chats().assertIsDisplayed()
        rule.onNodeWithTag(CHAT_SCREEN_TAG).assertDoesNotExist()
    }

    @Test
    fun forged_intent_extras_are_rejected_or_degraded() {
        val forged = Intent()
            .putExtra(NotificationRoute.EXTRA_ROUTE, "chat")
            .putExtra(NotificationRoute.EXTRA_PEER_ID, "../x")
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse(forged))
        val unknown = Intent().putExtra(NotificationRoute.EXTRA_ROUTE, "settings")
        assertNull(NotificationRoute.parse(unknown))
        assertNull(NotificationRoute.parse(Intent()))
        val built = NotificationRoute.intentFor(ApplicationProvider.getApplicationContext(), NotificationTarget.Conversations)
        assertEquals("com.asylo.nexa.MainActivity", built.component?.className)
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse(built))
    }
}
