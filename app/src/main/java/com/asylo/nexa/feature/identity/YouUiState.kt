// YouUiState - State, actions and events of the You tab.
package com.asylo.nexa.feature.identity

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.ui.UiText

/** The own QR code: generated off the main thread, never recycled while shown. */
@Immutable
sealed interface QrUi {
    data object Loading : QrUi
    data class Ready(val bitmap: ImageBitmap) : QrUi
    data object Error : QrUi
}

/**
 * You tab. [displayName] and [username] are null for Ghost (the title is "Ghost"); [avatar] is
 * only ever set for a Standard account with a photo. [fingerprint] is the device key fingerprint,
 * shared by every account on this phone; [keyMissing] when the device has no key pair yet.
 * [signedIn] is false while no account is signed in (e.g. during sign-out): the account-specific
 * parts (mode chip, Edit profile, Share) are hidden then, so nobody is shown as Standard by default.
 */
@Immutable
data class YouUiState(
    val loading: Boolean = true,
    val signedIn: Boolean = false,
    val isGhost: Boolean = false,
    val displayName: String? = null,
    val username: String? = null,
    val avatar: ImageBitmap? = null,
    val fingerprint: FingerprintUi? = null,
    val keyMissing: Boolean = false,
    val settingUpKeys: Boolean = false,
    val qr: QrUi = QrUi.Loading,
    val isSharing: Boolean = false,
) {
    /** Share and Edit profile exist only for a signed-in Standard account. */
    val isStandard: Boolean get() = signedIn && !isGhost

    /** Share is enabled once the QR is ready. */
    val canShare: Boolean get() = isStandard && qr is QrUi.Ready
}

sealed interface YouAction {
    /** The screen came back into view: re-read the photo (it may have changed in Edit profile). */
    data object Refresh : YouAction
    data object SetUpKeys : YouAction
    data object RetryQr : YouAction
    data object Share : YouAction
    data class ShareFinished(val shared: Boolean) : YouAction

    /** The share was interrupted (the tab left mid-write): not a failure, so no message. */
    data object ShareCancelled : YouAction
}

sealed interface YouEvent {
    /** Write the QR to the share cache and open the share sheet (needs a Context: UI layer). */
    data class ShareQr(val bitmap: ImageBitmap) : YouEvent
    data class ShowMessage(val message: UiText) : YouEvent
}
