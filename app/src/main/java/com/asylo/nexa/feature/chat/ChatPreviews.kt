// ChatPreviews - Previews of the Chat screen in its main states (sample data only).
package com.asylo.nexa.feature.chat

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.ui.messaging.MeshProblem
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

private const val PREVIEW_NOW = 1_764_000_000_000L

private val PreviewPeer = PeerHeaderUi(
    peerId = "a",
    title = "Amara",
    titleIsFingerprint = false,
    shortFingerprint = "7F3A 9C12 4B8E 0D1F",
    fingerprintHex = "7F3A9C124B8E0D1F2C6D91E0B3A85F4417C2D0E9A6B3F1580BD4E8155A0C33D1",
    avatarKeyHex = "7F3A9C124B8E0D1F2C6D91E0B3A85F4417C2D0E9A6B3F1580BD4E8155A0C33D1",
    isGhost = false,
    hasKey = true,
    trust = TrustLevel.Unverified,
    presence = PeerPresenceUi.Connected,
)

private val PreviewItems = listOf(
    ChatItem.Bubble("m3", null, "ok", true, PREVIEW_NOW, DeliveryIndicator.Failed, null, SendFailure.NO_PEER_KEY, true),
    ChatItem.Bubble("m2", "m2", "Yes, north side", true, PREVIEW_NOW - 60_000L, DeliveryIndicator.Queued, PREVIEW_NOW + 42 * 60_000L, null, false),
    ChatItem.Bubble("m1", "m1", "Are you at the gate?", false, PREVIEW_NOW - 120_000L, null, null, null, false),
    ChatItem.DayHeader("day", PREVIEW_NOW - 120_000L),
)

private val PreviewNavigation = ChatNavigation({}, {}, {}, {})

@Composable
private fun PreviewChat(state: ChatUiState) {
    NexaTheme(reducedMotion = true) {
        ChatScreen(
            state = state,
            draft = rememberTextFieldState(),
            onAction = {},
            onSend = {},
            navigation = PreviewNavigation,
        )
    }
}

@NexaPreviews
@Composable
private fun ChatOpenPreview() {
    PreviewChat(ChatUiState(peer = PreviewPeer, security = ChatSecurity.Open, items = PreviewItems, isLoading = false))
}

@NexaPreviews
@Composable
private fun ChatGatedPreview() {
    PreviewChat(ChatUiState(peer = PreviewPeer, sendBlock = SendBlock.NotTrusted, items = PreviewItems, isLoading = false))
}

@NexaPreviews
@Composable
private fun ChatMeshOffPreview() {
    PreviewChat(
        ChatUiState(peer = PreviewPeer, security = ChatSecurity.Open, items = PreviewItems, isLoading = false, meshBanner = MeshProblem.MeshOff),
    )
}
