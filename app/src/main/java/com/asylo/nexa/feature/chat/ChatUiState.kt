// ChatUiState - UI state, actions, events and UI models of the Chat screen.
package com.asylo.nexa.feature.chat

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.core.ui.messaging.MeshProblem
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

/**
 * Header identity. [title] is the display name, or the Short fingerprint for Ghost and nameless
 * peers ([titleIsFingerprint]); [fingerprintHex] is the fingerprint of the key messages would be
 * encrypted with (falls back to the stored profile key for display only).
 *
 * [avatarKeyHex] seeds the identicon only: the fingerprint hex of the signed-in account's stored
 * profile key for this peer, never the key store's, so the avatar matches Chats, New chat, Nearby,
 * Connectivity & power and PeerDetail. Null (no identicon) when the profile has no key.
 */
@Immutable
data class PeerHeaderUi(
    val peerId: String,
    val title: String,
    val titleIsFingerprint: Boolean,
    val shortFingerprint: String?,
    val fingerprintHex: String?,
    val avatarKeyHex: String?,
    val isGhost: Boolean,
    val hasKey: Boolean,
    val trust: TrustLevel,
    val presence: PeerPresenceUi,
)

/** What the chat can honestly claim about messages you send. Null while sending is blocked. */
enum class ChatSecurity { Open, Encrypted }

/** Why the composer is replaced (most severe first: Blocked, NotTrusted, NoKey). */
enum class SendBlock { Blocked, NotTrusted, NoKey }

/** Items of the reversed message list: index 0 is the newest (bottom). */
@Immutable
sealed interface ChatItem {
    val key: String

    data class DayHeader(override val key: String, val dayMillis: Long) : ChatItem

    /**
     * One message. [key] stays stable from the optimistic bubble (client id) to the stored message
     * (bundle id). [local] marks bubbles that only exist on screen (sending or failed, not stored).
     * [failure] is set only for local failures; [delivery] is null for incoming messages.
     */
    data class Bubble(
        override val key: String,
        val messageId: String?,
        val text: String?,
        val outgoing: Boolean,
        val timeMillis: Long,
        val delivery: DeliveryIndicator?,
        val relayEndsAt: Long?,
        val failure: SendFailure?,
        val local: Boolean,
    ) : ChatItem {
        val canRetry: Boolean get() = local && failure != null
    }
}

@Immutable
sealed interface ChatSheet {
    data class MessageInfo(val key: String) : ChatSheet
    data object RelayWindow : ChatSheet
}

@Immutable
data class ChatUiState(
    val peer: PeerHeaderUi,
    val security: ChatSecurity? = null,
    val bannerCollapsed: Boolean = false,
    val sendBlock: SendBlock? = null,
    val items: List<ChatItem> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    val isConnecting: Boolean = false,
    val meshBanner: MeshProblem? = null,
    val sheet: ChatSheet? = null,
) {
    /** The bubble the Message info sheet is about, if it still exists. */
    val infoBubble: ChatItem.Bubble?
        get() = (sheet as? ChatSheet.MessageInfo)?.let { info ->
            items.firstOrNull { it.key == info.key } as? ChatItem.Bubble
        }
}

sealed interface ChatAction {
    data class Send(val text: String) : ChatAction
    data class Retry(val key: String) : ChatAction
    data class Copy(val key: String) : ChatAction
    data class OpenInfo(val key: String) : ChatAction
    data object OpenRelayWindow : ChatAction
    data object DismissSheet : ChatAction
    data object ConnectNow : ChatAction
    data object Unblock : ChatAction
    data object Attach : ChatAction
    data object Mic : ChatAction
    data object ToggleSecurityBanner : ChatAction
    data object RetryLoad : ChatAction

    /**
     * Verify is being opened from this chat ([Verify & trust] or Message info [Verify]), right
     * before navigating. Only a change to TRUSTED after this (and before [ScreenResumed]) is
     * announced here; PeerDetail opened from the header announces its own.
     */
    data object VerifyOpened : ChatAction

    /**
     * The chat is back on screen (lifecycle RESUMED). A Verify opened from here and left without
     * trusting no longer counts, so a later trust change made elsewhere isn't announced here.
     */
    data object ScreenResumed : ChatAction
}

sealed interface ChatEvent {
    data class Snackbar(val message: UiText) : ChatEvent

    /** A send failed: put its text back in the composer (if the composer is empty). */
    data class RestoreDraft(val text: String) : ChatEvent

    /** A failed message is being retried: clear the composer if it still holds the same text. */
    data class ClearDraftIfEquals(val text: String) : ChatEvent

    /** Copy [text] to the clipboard, marked sensitive. */
    data class CopyText(val text: String) : ChatEvent
}
