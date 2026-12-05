// DeepLinkTest - Notification deep links on a real device: signed-out drop, Chat and Chats landing, forged routes.
package com.asylo.nexa

import android.content.Intent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The deep-link contract of MainActivity (extras [NotificationRoute.EXTRA_ROUTE] and
 * [NotificationRoute.EXTRA_PEER_ID]) end to end, through the real launch and new-intent paths.
 * Extras are untrusted: any app can start the exported launcher alias with them.
 */
@RunWith(AndroidJUnit4::class)
class DeepLinkTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun startSignedOut() = TestSession.signOut()

    @After
    fun signOutAgain() = TestSession.signOut()

    @Test
    fun a_chat_link_while_signed_out_keeps_welcome_and_is_not_applied_after_sign_in() {
        // A peer the Ghost knows: a link wrongly kept for after sign-in would open its chat.
        TestSession.signInAsGhost()
        val ghost = TestSession.activeUserId()
        val knownPeer = TestSession.seedKnownPeer()
        TestSession.signOut()
        val link = chatLink(knownPeer)
        // A well-formed link: only the signed-out gate may drop it.
        assertEquals(NotificationTarget.Chat(knownPeer), NotificationRoute.parse(link))

        ActivityScenario.launch<MainActivity>(link).use { scenario ->
            compose.waitForWelcome()
            assertNull("A link that arrives while signed out is dropped, not parked", scenario.pendingDeepLink())
            assertFalse(compose.exists(chatScreen))

            TestSession.signInAsGhost()
            assertEquals("The same Ghost, which knows the peer, is back", ghost, TestSession.activeUserId())

            compose.waitPastPrimer("Signed in") { compose.exists(chatsScreen) || compose.exists(chatScreen) }
            compose.settle()
            assertFalse("The dropped chat link never opens", compose.exists(chatScreen))
            compose.waitForChats()
            assertNull(scenario.pendingDeepLink())
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun a_conversations_link_while_signed_in_lands_on_chats() {
        TestSession.signInAsGhost()
        ActivityScenario.launch<MainActivity>(mainActivityIntent()).use { scenario ->
            compose.waitForChats()
            compose.openTab(R.string.nav_tab_you)

            // The exact intent a message notification carries.
            scenario.deliverNewIntent(NotificationRoute.intentFor(targetContext, NotificationTarget.Conversations))

            compose.waitForChats()
            assertNull("The link is applied once, then cleared", scenario.pendingDeepLink())
        }
    }

    @Test
    fun a_chat_link_on_a_cold_start_while_signed_in_opens_the_chat() {
        // Chats is the default landing, so only a Chat link shows that a cold-start link is applied.
        TestSession.signInAsGhost()
        val link = chatLink(TestSession.seedKnownPeer())

        ActivityScenario.launch<MainActivity>(link).use { scenario ->
            compose.waitForChat()
            compose.waitUntil("The cold-start link is consumed", UI_TIMEOUT_MS) { scenario.pendingDeepLink() == null }
        }
    }

    @Test
    fun a_forged_route_changes_nothing_and_does_not_crash() {
        TestSession.signInAsGhost()
        ActivityScenario.launch<MainActivity>(mainActivityIntent()).use { scenario ->
            compose.waitForChats()
            compose.openTab(R.string.nav_tab_you)

            val forged = Intent(targetContext, MainActivity::class.java)
                .putExtra(NotificationRoute.EXTRA_ROUTE, FORGED_ROUTE)
                .putExtra(NotificationRoute.EXTRA_PEER_ID, FORGED_ROUTE)
            assertNull(NotificationRoute.parse(forged))
            scenario.deliverNewIntent(forged)
            // Give a wrongly accepted link every chance to switch tabs before looking.
            compose.settle()

            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            compose.onNode(navTab(R.string.nav_tab_you)).assertIsSelected()
            val openSettings = hasContentDescription(string(R.string.identity_you_settings)) and hasClickAction()
            assertFalse("Still on You, not Chats", compose.exists(chatsScreen))
            assertTrue("The You screen is still shown", compose.exists(openSettings))
            assertNull(scenario.pendingDeepLink())
        }
    }

    @Test
    fun a_forged_route_on_a_cold_start_opens_the_app_normally() {
        TestSession.signInAsGhost()
        val forged = mainActivityIntent()
            .putExtra(NotificationRoute.EXTRA_ROUTE, FORGED_ROUTE)
            .putExtra(NotificationRoute.EXTRA_PEER_ID, UUID.randomUUID().toString())

        ActivityScenario.launch<MainActivity>(forged).use { scenario ->
            compose.waitForChats()
            assertNull(scenario.pendingDeepLink())
            assertFalse(compose.exists(chatScreen))
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    private fun chatLink(peerId: String) = mainActivityIntent()
        .putExtra(NotificationRoute.EXTRA_ROUTE, NotificationRoute.ROUTE_CHAT)
        .putExtra(NotificationRoute.EXTRA_PEER_ID, peerId)

    private companion object {
        /** Path trickery in place of a route name. */
        const val FORGED_ROUTE = "../x"
    }
}
