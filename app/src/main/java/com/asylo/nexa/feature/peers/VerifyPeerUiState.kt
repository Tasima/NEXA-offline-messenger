// VerifyPeerUiState - State, actions and one-shot events of the code comparison screen.
package com.asylo.nexa.feature.peers

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.ui.UiText

@Immutable
sealed interface VerifyPeerUiState {
    data object Loading : VerifyPeerUiState

    /** No profile for this device under the signed-in account, so nothing can be trusted. */
    data object NotFound : VerifyPeerUiState

    /**
     * @property theirCode the peer's key fingerprint; null = NoKey (both compare buttons disabled).
     * @property yourCode this phone's device-key fingerprint; null when the keys aren't set up.
     */
    data class Content(
        val peerTitle: PeerTitleUi,
        val trust: TrustLevel,
        val theirCode: FingerprintUi?,
        val yourCode: FingerprintUi?,
        val qrCheck: QrCheck = QrCheck.None,
        val showMismatchDialog: Boolean = false,
        val busy: Boolean = false,
    ) : VerifyPeerUiState {
        val hasKey: Boolean get() = theirCode != null
    }
}

/** Result of the optional QR device-ID check. It never says anything about the key. */
enum class QrCheck { None, SameDevice, DifferentDevice }

sealed interface VerifyPeerAction {
    data object CodesMatch : VerifyPeerAction
    data object CodesDontMatch : VerifyPeerAction
    data object ConfirmBlock : VerifyPeerAction
    data object DismissDialog : VerifyPeerAction
    data class QrScanned(val deviceId: String) : VerifyPeerAction
}

sealed interface VerifyPeerEvent {
    /** Trusted: the shell pops back (the contact screen announces it). */
    data object Verified : VerifyPeerEvent

    /** Blocked after a mismatch: leave the screen. */
    data object Blocked : VerifyPeerEvent

    data class ShowMessage(val text: UiText) : VerifyPeerEvent
}
