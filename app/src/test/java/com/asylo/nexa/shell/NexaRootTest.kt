package com.asylo.nexa.shell

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.statusbar.GLOBAL_STATUS_BAR_TAG
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.feature.stub.ROUTE_STUB_TAG_PREFIX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: NexaRoot over a fake session swaps graphs and draws the signed-in chrome. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class NexaRootTest {

    @get:Rule
    val rule = createComposeRule()

    private val session = FakeSessionRepository(SessionState.SignedOut)
    private val peer = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"
    private val shell = FakeShell(knownPeers = setOf(peer))

    private fun stub(title: String) = rule.onNodeWithTag(ROUTE_STUB_TAG_PREFIX + title)
    private fun tab(label: String) = rule.onNode(hasText(label) and isSelectable())

    private fun setRoot(): AuthGateViewModel {
        val gate = AuthGateViewModel(session, SavedStateHandle())
        rule.setContent { NexaRoot(authGate = gate, deps = shell.deps) }
        return gate
    }

    @Test
    fun signed_out_shows_welcome_without_status_bar() {
        setRoot()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertDoesNotExist()
        // TODO(P5-merge): About (like every real route with a ViewModel) builds it from AppModule, whose
        //  SessionController loads libsodium, which can't load in JVM tests; give the shell test a way to
        //  render routes over fakes before navigating into them again.
    }

    @Test
    fun signed_in_shows_the_chats_tab_with_status_bar_and_navigation() {
        setRoot()
        session.session.value = SessionState.SignedIn(account())
        rule.waitForIdle()

        stub("Chats").assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertIsDisplayed()
        tab("Chats").assertIsSelected()
        tab("Nearby").assertIsNotSelected()
        tab("You").assertIsNotSelected()
        // Robolectric grants no runtime permissions, so MeshAutoStart must not start the mesh.
        assertEquals(0, shell.mesh.ensureStartedCalls)
    }

    @Test
    fun tabs_switch_and_the_status_bar_opens_the_control_panel() {
        setRoot()
        session.session.value = SessionState.SignedIn(account())
        rule.waitForIdle()

        tab("Nearby").performClick()
        rule.waitForIdle()
        stub("Nearby").assertIsDisplayed()
        tab("Nearby").assertIsSelected()

        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).performClick()
        rule.waitForIdle()
        stub("Connectivity & power").assertIsDisplayed()
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertIsDisplayed()
    }

    @Test
    fun sign_out_returns_to_welcome() {
        session.session.value = SessionState.SignedIn(account())
        setRoot()
        stub("Chats").assertIsDisplayed()
        session.session.value = SessionState.SignedOut
        rule.waitForIdle()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
    }

    @Test
    fun pending_deep_link_applies_only_after_sign_in() {
        val gate = setRoot()
        val intent = NotificationRoute.intentFor(ApplicationProvider.getApplicationContext(), NotificationTarget.Chat(peer))
        DeepLinkHandler.handle(intent, gate)
        rule.waitForIdle()
        rule.onNodeWithText("Messages that travel without the internet.").assertIsDisplayed()
        assertEquals(NotificationTarget.Chat(peer), gate.pendingDeepLink.value)

        session.session.value = SessionState.SignedIn(account())
        rule.waitForIdle()
        stub("Chat").assertIsDisplayed()
        assertNull(gate.pendingDeepLink.value)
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
