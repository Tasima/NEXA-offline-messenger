// ConversationsPreviews - Previews of the Chats tab in its main states (sample data only).
package com.asylo.nexa.feature.conversations

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

private val PreviewRows = listOf(
    ConversationRowUi(
        peerId = "a",
        title = "Amara Okafor",
        titleIsFingerprint = false,
        shortFingerprint = "7F3A 9C12 4B8E 0D1F",
        fingerprintHex = "7F3A9C124B8E0D1F2C6D91E0B3A85F4417C2D0E9A6B3F1580BD4E8155A0C33D1",
        isGhost = false,
        preview = "Yes, north side",
        previewOutgoing = true,
        lastDelivery = DeliveryIndicator.Queued,
        lastRelayEndsAt = null,
        timestampMillis = 0L,
        presence = PeerPresenceUi.Connected,
        trust = TrustLevel.Trusted,
        lastSeenMillis = 0L,
    ),
    ConversationRowUi(
        peerId = "g",
        title = "A1B2 C3D4 E5F6 0718",
        titleIsFingerprint = true,
        shortFingerprint = null,
        fingerprintHex = "A1B2C3D4E5F60718" + "5A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158",
        isGhost = true,
        preview = "See you at the gate",
        previewOutgoing = false,
        lastDelivery = null,
        lastRelayEndsAt = null,
        timestampMillis = 0L,
        presence = PeerPresenceUi.Unknown,
        trust = TrustLevel.Unverified,
        lastSeenMillis = 0L,
    ),
)

private val PreviewNavigation = ConversationsNavigation({}, {}, {}, {}, {}, {}, {})

@Composable
private fun PreviewScreen(state: ConversationsUiState, mode: NexaIdentityMode = NexaIdentityMode.Standard) {
    NexaTheme(identityMode = mode, reducedMotion = true) {
        ConversationsScreen(
            state = state,
            query = rememberTextFieldState(),
            onAction = {},
            navigation = PreviewNavigation,
        )
    }
}

@NexaPreviews
@Composable
private fun ConversationsRowsPreview() {
    PreviewScreen(ConversationsUiState(isLoading = false, rows = PreviewRows))
}

@NexaPreviews
@Composable
private fun ConversationsEmptyGhostPreview() {
    PreviewScreen(
        ConversationsUiState(isLoading = false, banner = MeshBanner.MeshOff, empty = ConversationsEmpty.NoConversations),
        NexaIdentityMode.Ghost,
    )
}
