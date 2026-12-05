package com.asylo.nexa.feature.controlpanel

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.PeerLabelUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: relay queue rows (ring + caption), the carried count and the empty state. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class RelayQueueScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val now = 10_000_000L
    private val hour = 3_600_000L
    private val opened = mutableListOf<String>()
    private val clock = mutableLongStateOf(now)

    private fun bundle(id: String, state: DeliveryIndicator, ageMinutes: Long, tried: Int) = QueuedBundleUi(
        bundleId = id,
        destinationId = "dest-$id",
        to = PeerLabelUi(UiText.Raw("Thandi $id"), false, null, false, null, false, null),
        state = state,
        createdAt = now - ageMinutes * 60_000L,
        windowEndsAt = now - ageMinutes * 60_000L + hour,
        attemptedPeerCount = tried,
    )

    private fun show(state: RelayQueueUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            RelayQueueScreen(state, onBack = {}, onOpenChat = { opened += it }, now = clock)
        }
    }

    @Test
    fun own_rows_show_recipient_time_left_and_relays_tried() {
        show(
            RelayQueueUiState(
                isLoading = false,
                own = listOf(
                    bundle("a", DeliveryIndicator.Queued, ageMinutes = 18, tried = 2),
                    bundle("b", DeliveryIndicator.Forwarded, ageMinutes = 50, tried = 1),
                    bundle("c", DeliveryIndicator.Queued, ageMinutes = 70, tried = 0),
                    bundle("d", DeliveryIndicator.Forwarded, ageMinutes = 65, tried = 3),
                ),
                carryingForOthers = 3,
            ),
        )
        rule.onNodeWithText("Messages wait up to 1 hour for a route, then NEXA stops trying.").assertIsDisplayed()
        rule.onNodeWithText("Queued · 42 minutes left").assertIsDisplayed()
        rule.onNodeWithText("Tried 2 relays").assertIsDisplayed()
        // A relay holds a Forwarded bundle: never "retrying", always "delivery not confirmed".
        rule.onNodeWithText("Forwarded · delivery not confirmed · 10 minutes left").assertIsDisplayed()
        rule.onNodeWithText("Relay window over · NEXA stopped retrying").assertIsDisplayed()
        rule.onNodeWithText("No relay tried yet").assertIsDisplayed()
        // The ring states the same time left for TalkBack.
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "42 minutes left"), useUnmergedTree = true)
            .assertExists()

        rule.onNodeWithText("To Thandi a").performClick()
        assertEquals(listOf("dest-a"), opened)

        // After the window a Forwarded bundle may still arrive: it keeps "delivery not confirmed".
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Tried 3 relays"))
        rule.onNodeWithText("Forwarded · delivery not confirmed").assertIsDisplayed()
    }

    @Test
    fun carried_bundles_are_a_count_with_the_privacy_note() {
        show(RelayQueueUiState(isLoading = false, own = emptyList(), carryingForOthers = 3))
        rule.onNodeWithText("None of your messages are waiting.").assertIsDisplayed()
        rule.onNodeWithText("3 messages").assertIsDisplayed()
        rule.onNodeWithText(
            "NEXA doesn't show these here. Open-mode messages aren't encrypted, and relays can see which devices are talking.",
        ).assertIsDisplayed()
    }

    @Test
    fun empty_queue_says_nothing_is_waiting() {
        show(RelayQueueUiState(isLoading = false))
        rule.onNodeWithText("Nothing waiting").assertIsDisplayed()
    }
}
