// PeerDetailUiState - State, actions and one-shot events of the contact detail screen.
package com.asylo.nexa.feature.peers

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.ui.UiText

@Immutable
sealed interface PeerDetailUiState {
    data object Loading : PeerDetailUiState

    /** No profile for this device under the signed-in account. */
    data object NotFound : PeerDetailUiState

    /**
     * @property fingerprint the peer's full key fingerprint; null when no key was exchanged yet.
     * @property avatarKeyHex identicon seed only: the fingerprint hex of the account's stored
     *   profile key (not [fingerprint], which is the key store's), so the avatar matches every
     *   other screen. Null (no identicon) when the profile has no key.
     * @property lastSeenAt last handshake or heartbeat; formatted relative to "now" in the UI.
     * @property keysExchangedAt last completed key handshake, if any.
     * @property keyChanged the key changed since the last verification (in memory only).
     */
    data class Content(
        val deviceId: String,
        val title: PeerTitleUi,
        val isGhostPeer: Boolean,
        val fingerprint: FingerprintUi?,
        val avatarKeyHex: String?,
        val trust: TrustLevel,
        val presence: PeerPresenceUi,
        val lastSeenAt: Long?,
        val keysExchangedAt: Long?,
        val keyChanged: Boolean,
        val security: PeerSecurityUi,
        val dialog: PeerDetailDialog? = null,
        val busy: Boolean = false,
    ) : PeerDetailUiState {
        val hasKey: Boolean get() = fingerprint != null
        val isConnected: Boolean get() = presence == PeerPresenceUi.Connected
    }
}

enum class PeerPresenceUi { Connected, InRange, Away }

/**
 * What happens to messages you send this peer, given the security mode and trust:
 * Open mode never encrypts; Trusted-only encrypts only for trusted peers with a key.
 */
enum class PeerSecurityUi { NotEncrypted, Encrypted, CantSendUntilVerified, Blocked }

enum class PeerDetailDialog { ConfirmBlock, ConfirmRemoveTrust }

sealed interface PeerDetailAction {
    data object BlockClicked : PeerDetailAction
    data object ConfirmBlock : PeerDetailAction
    data object RemoveTrustClicked : PeerDetailAction
    data object ConfirmRemoveTrust : PeerDetailAction
    data object Unblock : PeerDetailAction
    data object DismissDialog : PeerDetailAction
    data object Disconnect : PeerDetailAction

    /**
     * Verify is being opened from this screen, right before navigating. Only a change to TRUSTED
     * after this (and before [ScreenResumed]) is announced here.
     */
    data object VerifyOpened : PeerDetailAction

    /**
     * The screen is back on screen (lifecycle RESUMED). A Verify opened from here and left without
     * trusting no longer counts, so a later trust given elsewhere isn't announced here.
     */
    data object ScreenResumed : PeerDetailAction
}

sealed interface PeerDetailEvent {
    data class ShowMessage(val text: UiText) : PeerDetailEvent
}
