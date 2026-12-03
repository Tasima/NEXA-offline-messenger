package com.asylo.nexa.feature.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.chat.component.CHAT_COMPOSER_INPUT_TAG
import com.asylo.nexa.feature.chat.component.CHAT_SEND_TAG
import com.asylo.nexa.testing.FakeFeatureDependencies
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric: ChatRoute over [FakeFeatureDependencies]. "<name> is trusted" shows in the chat
 * only after Verify was opened from it ([Verify & trust], Message info [Verify]), not after
 * Contact details (PeerDetail announces its own) and not after a Verify left without trusting.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ChatRouteTest {

    @get:Rule
    val rule = createComposeRule()

    private val features = FakeFeatureDependencies()
    private val navigated = mutableListOf<String>()
    private lateinit var lifecycle: ScreenLifecycle

    /** The chat entry's lifecycle, driven by the test (Nav3 gives each entry its own). */
    private class ScreenLifecycle : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private fun setRoute(mode: MessagingSecurityMode) {
        features.settings.messagingSecurityModeFlow.value = mode
        features.networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.OPEN, AMARA_KEY))
        features.keys.keys[AMARA] = AMARA_KEY
        lifecycle = ScreenLifecycle()
        rule.setContent {
            CompositionLocalProvider(
                LocalFeatureDependencies provides features,
                LocalLifecycleOwner provides lifecycle,
            ) {
                NexaTheme(reducedMotion = true) {
                    ChatRoute(
                        peerId = AMARA,
                        onBack = { navigated += "back" },
                        onOpenPeer = { navigated += "peer" },
                        onOpenSafety = { navigated += "safety" },
                        onVerifyPeer = { navigated += "verify" },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    /** What VerifyPeer's "Codes match: trust" leaves behind (the catalog now says TRUSTED). */
    private fun peerBecomesTrusted() {
        rule.runOnIdle { features.networking.setPeers(peerProfile(AMARA, "Amara", PeerVisibility.TRUSTED, AMARA_KEY)) }
        rule.waitForIdle()
    }

    private fun announcement() = rule.onNodeWithText("Amara is trusted")

    @Test
    fun verify_and_trust_from_the_composer_gate_is_announced_in_the_chat() {
        setRoute(MessagingSecurityMode.REQUIRE_TRUSTED)
        rule.onNodeWithText("Verify & trust").performClick()
        assertEquals(listOf("verify"), navigated)

        peerBecomesTrusted()

        announcement().assertIsDisplayed()
    }

    @Test
    fun verify_from_message_info_is_announced_in_the_chat() {
        features.messaging.sendResults += SendResult.Failed(SendFailure.RECIPIENT_NOT_TRUSTED)
        setRoute(MessagingSecurityMode.OPEN)
        rule.onNodeWithTag(CHAT_COMPOSER_INPUT_TAG).performTextInput("on my way")
        rule.onNodeWithTag(CHAT_SEND_TAG).performClick()
        rule.onNode(hasContentDescription("Not sent · they aren't trusted", substring = true)).assertIsDisplayed()
        rule.onNode(hasContentDescription("You, ", substring = true)).performClick()
        rule.onNodeWithText("Verify").performScrollTo().performClick()
        assertEquals(listOf("verify"), navigated)

        peerBecomesTrusted()

        announcement().assertIsDisplayed()
    }

    @Test
    fun trust_given_from_contact_details_is_not_announced_again_in_the_chat() {
        setRoute(MessagingSecurityMode.REQUIRE_TRUSTED)
        rule.onNodeWithContentDescription("Contact details").performClick()
        assertEquals(listOf("peer"), navigated)

        // PeerDetail -> Verify -> trusted: PeerDetail shows the snackbar, the chat must not.
        peerBecomesTrusted()

        announcement().assertDoesNotExist()
    }

    @Test
    fun a_verify_left_without_trusting_is_forgotten_once_the_chat_is_back_on_screen() {
        setRoute(MessagingSecurityMode.REQUIRE_TRUSTED)
        rule.onNodeWithText("Verify & trust").performClick()
        // Verify covers the chat, then the user goes back without trusting.
        rule.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.STARTED }
        rule.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.RESUMED }
        rule.waitForIdle()

        // Trust given later from somewhere else.
        peerBecomesTrusted()

        announcement().assertDoesNotExist()
    }
}
