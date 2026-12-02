// GhostSetupUiState - Steps, actions and events of Ghost identity creation / resume.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.ui.UiText

/** A Ghost vault that can be resumed; [shortFingerprint] is null when the device key is missing. */
@Immutable
data class ResumableGhostUi(val shortFingerprint: String?)

enum class GhostSetupError { SecureStorageUnavailable, RegistrationFailed }

@Immutable
sealed interface GhostSetupUiState {
    /** Loading the vault status (brief; renders like Intro without actions). */
    data object Loading : GhostSetupUiState

    data class Intro(
        val acknowledged: Boolean = false,
        val resumable: ResumableGhostUi? = null,
        val confirmStartNew: Boolean = false,
    ) : GhostSetupUiState

    /** Creation or resume in flight; Back is ignored. */
    data object Creating : GhostSetupUiState

    /** Signed in as the Ghost; the user enters NEXA from here. */
    data class Ready(val fingerprint: FingerprintUi?, val handle: String) : GhostSetupUiState

    data class Error(val reason: GhostSetupError) : GhostSetupUiState
}

sealed interface GhostSetupAction {
    data class Acknowledge(val checked: Boolean) : GhostSetupAction
    data object Create : GhostSetupAction
    data object Resume : GhostSetupAction
    data object StartNew : GhostSetupAction
    data object ConfirmStartNew : GhostSetupAction
    data object DismissStartNew : GhostSetupAction
    data object TryAgain : GhostSetupAction
}

sealed interface GhostSetupEvent {
    /** Creation ended without a Ghost session: the shell's onboarding hold must be released. */
    data object ReleaseHold : GhostSetupEvent
    data class ShowMessage(val message: UiText) : GhostSetupEvent
}
