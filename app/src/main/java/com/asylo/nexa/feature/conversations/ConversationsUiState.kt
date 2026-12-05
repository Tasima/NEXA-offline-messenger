// ConversationsUiState - UI state, actions and UI models of the Chats tab.
package com.asylo.nexa.feature.conversations

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

/** The filter chips. [All] never shows blocked peers; [Blocked] is the only way to see them. */
enum class ConversationFilter { All, Connected, Trusted, Blocked }

/** Why the list is empty (each has its own copy and action). */
@Immutable
sealed interface ConversationsEmpty {
    /** No conversation at all (outside the Blocked filter). */
    data object NoConversations : ConversationsEmpty
    data class NothingInFilter(val filter: ConversationFilter) : ConversationsEmpty
    data class NoSearchMatch(val query: String) : ConversationsEmpty
}

/**
 * The one banner shown above the list when the mesh can't work (most blocking first).
 * [RelayPaused]: Android stopped the relay's service; its button restarts the mesh.
 */
enum class MeshBanner { NoAccess, RadiosOff, RelayPaused, MeshOff }

/**
 * One conversation row. [title] is the display name, or the Short fingerprint for Ghost and
 * nameless peers ([titleIsFingerprint]). [fingerprintHex] is the full fingerprint of the
 * account's stored profile key (identicon seed, as on every avatar, and search), never the key bytes.
 */
@Immutable
data class ConversationRowUi(
    val peerId: String,
    val title: String,
    val titleIsFingerprint: Boolean,
    val shortFingerprint: String?,
    val fingerprintHex: String?,
    val isGhost: Boolean,
    val preview: String?,
    val previewOutgoing: Boolean,
    val lastDelivery: DeliveryIndicator?,
    val lastRelayEndsAt: Long?,
    val timestampMillis: Long,
    val presence: PeerPresenceUi,
    val trust: TrustLevel,
    val lastSeenMillis: Long,
)

/** A known contact without a conversation, offered in the New-chat sheet. */
@Immutable
data class ContactRowUi(
    val peerId: String,
    val title: String,
    val titleIsFingerprint: Boolean,
    val shortFingerprint: String?,
    val fingerprintHex: String?,
    val isGhost: Boolean,
    val trust: TrustLevel,
    val presence: PeerPresenceUi,
)

/** New-chat sheet content: nearby count and known contacts (blocked peers excluded). */
@Immutable
data class NewChatSheetUi(
    val inRangeCount: Int,
    val knownContacts: List<ContactRowUi>,
)

/**
 * @property rows the rows after filter and search, newest conversation first.
 * @property newChat non-null while the New-chat sheet is open.
 */
@Immutable
data class ConversationsUiState(
    val isLoading: Boolean = true,
    val rows: List<ConversationRowUi> = emptyList(),
    val filter: ConversationFilter = ConversationFilter.All,
    val query: String = "",
    val empty: ConversationsEmpty? = null,
    val banner: MeshBanner? = null,
    val loadError: Boolean = false,
    val newChat: NewChatSheetUi? = null,
)

sealed interface ConversationsAction {
    data class SelectFilter(val filter: ConversationFilter) : ConversationsAction
    data class QueryChanged(val query: String) : ConversationsAction
    data object OpenNewChat : ConversationsAction
    data object DismissNewChat : ConversationsAction
    data object Retry : ConversationsAction
    data class NearbyPermissionChanged(val granted: Boolean) : ConversationsAction
    /** Restart on the relay-paused banner. */
    data object RestartMesh : ConversationsAction
}
