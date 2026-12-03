package com.asylo.nexa.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.feature.chat.ChatSecurity
import com.asylo.nexa.feature.chat.PeerHeaderUi
import com.asylo.nexa.feature.chat.component.ChatTopBar
import com.asylo.nexa.feature.controlpanel.ConnectedPeerRow
import com.asylo.nexa.feature.controlpanel.ConnectedPeerUi
import com.asylo.nexa.feature.conversations.ConversationRow
import com.asylo.nexa.feature.conversations.ConversationRowUi
import com.asylo.nexa.feature.networking.NearbyPeerRow
import com.asylo.nexa.feature.networking.NearbyPeerUi
import com.asylo.nexa.feature.networking.NearbyRowKind
import com.asylo.nexa.feature.networking.PeerLabelUi
import com.asylo.nexa.feature.peers.PREVIEW_NOW
import com.asylo.nexa.feature.peers.PeerDetailScreen
import com.asylo.nexa.feature.peers.previewPeerContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric: every peer avatar is drawn from its UI state's avatar key, not from the key its
 * fingerprint text shows. Each composable gets a state where the two disagree (key store or
 * transport key shown, profile key for the avatar) and must record the profile key's hex
 * ([IdenticonKeyHex], set by [rememberIdenticon] from the same input as the seed). Without an
 * avatar key nothing is recorded: the neutral avatar, even though a key is shown.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AvatarKeyWiringTest {

    @get:Rule
    val rule = createComposeRule()

    private fun render(content: @Composable () -> Unit) = rule.setContent {
        NexaTheme(reducedMotion = true) { Column { content() } }
    }

    private fun recordedKeys(): List<String> = rule
        .onAllNodes(SemanticsMatcher.keyIsDefined(IdenticonKeyHex), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { it.config[IdenticonKeyHex] }

    private fun header(avatar: String?) = PeerHeaderUi(
        peerId = "peer-1",
        title = "Amara",
        titleIsFingerprint = false,
        shortFingerprint = "7F3A 9C12 4B8E 0D1F",
        fingerprintHex = SHOWN,
        avatarKeyHex = avatar,
        isGhost = false,
        hasKey = true,
        trust = TrustLevel.Trusted,
        presence = PeerPresenceUi.Connected,
    )

    private fun label(avatar: String?) =
        PeerLabelUi(UiText.Raw("Amara"), false, UiText.Raw("7F3A 9C12 4B8E 0D1F"), true, SHOWN, false, avatar)

    @Composable
    private fun ChatTopBarOf(avatar: String?) =
        ChatTopBar(peer = header(avatar), security = ChatSecurity.Encrypted, nowMillis = 0L, onBack = {}, onOpenPeer = {})

    @Composable
    private fun PeerDetailOf(avatar: String?) = PeerDetailScreen(
        state = previewPeerContent().copy(fingerprint = FingerprintUi(SHOWN), avatarKeyHex = avatar),
        snackbarHostState = SnackbarHostState(),
        nowMillis = PREVIEW_NOW,
        onAction = {},
        onBack = {},
        onMessage = {},
        onVerify = {},
        onOpenSafety = {},
        onCopyDeviceId = {},
        onCopied = {},
    )

    @Composable
    private fun NearbyRowOf(avatar: String?) = NearbyPeerRow(
        peer = NearbyPeerUi(key = "peer-1", endpointId = "e1", deviceId = "peer-1", label = label(avatar), trust = TrustLevel.Unverified),
        kind = NearbyRowKind.Connected,
        onConnect = {},
        onCancel = {},
        onMessage = {},
        onOpenPeer = {},
    )

    @Composable
    private fun ConnectedRowOf(avatar: String?) = ConnectedPeerRow(
        peer = ConnectedPeerUi(key = "peer-1", deviceId = "peer-1", endpointId = "e1", label = label(avatar)),
        disconnecting = false,
        onDisconnect = {},
        onOpenPeer = {},
    )

    @Test
    fun the_chat_top_bar_draws_the_profile_key_not_the_key_its_fingerprint_shows() {
        render { ChatTopBarOf(PROFILE) }
        assertEquals(listOf(PROFILE), recordedKeys())
    }

    @Test
    fun peer_detail_draws_the_profile_key_not_the_key_its_fingerprint_shows() {
        render { PeerDetailOf(PROFILE) }
        assertEquals(listOf(PROFILE), recordedKeys())
    }

    @Test
    fun nearby_and_connectivity_rows_draw_the_profile_key_not_the_transport_key() {
        render {
            NearbyRowOf(PROFILE)
            ConnectedRowOf(PROFILE)
        }
        assertEquals(listOf(PROFILE, PROFILE), recordedKeys())
    }

    @Test
    fun a_chats_row_draws_its_profile_key() {
        val row = ConversationRowUi(
            peerId = "peer-1",
            title = "Amara",
            titleIsFingerprint = false,
            shortFingerprint = "1C2D 3E4F 5A6B 7C8D",
            fingerprintHex = PROFILE,
            isGhost = false,
            preview = "hi",
            previewOutgoing = false,
            lastDelivery = null,
            lastRelayEndsAt = null,
            timestampMillis = 0L,
            presence = PeerPresenceUi.Unknown,
            trust = TrustLevel.Unverified,
            lastSeenMillis = 0L,
        )
        render { ConversationRow(row = row, nowMillis = 0L, onOpenChat = {}, onOpenPeer = {}) }
        assertEquals(listOf(PROFILE), recordedKeys())
    }

    @Test
    fun without_an_avatar_key_every_avatar_is_neutral_although_a_key_is_shown() {
        render {
            ChatTopBarOf(null)
            NearbyRowOf(null)
            ConnectedRowOf(null)
            PeerDetailOf(null) // last: it fills the rest of the screen
        }
        assertTrue(rule.onAllNodesWithText("Thandi", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(emptyList<String>(), recordedKeys())
    }

    private companion object {
        /** The key a fingerprint text shows (key store or transport). */
        const val SHOWN = "7F3A9C124B8E0D1F2C6D91E0B3A85F4417C2D0E9A6B3F1580BD4E8155A0C33D1"

        /** The account's stored profile key: the only avatar seed. */
        const val PROFILE = "1C2D3E4F5A6B7C8D9E0F1A2B3C4D5E6F708192A3B4C5D6E7F8091A2B3C4D5E6F"
    }
}
