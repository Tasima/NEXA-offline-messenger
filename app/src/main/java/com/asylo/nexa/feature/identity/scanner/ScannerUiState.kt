// ScannerUiState - State, actions and events of the QR scanner.
package com.asylo.nexa.feature.identity.scanner

import androidx.compose.runtime.Immutable

/** What the hint under the viewfinder says. */
enum class ScanStatus { Aiming, NotNexa, OwnCode }

/** Whether the camera can be used, mapped from the permission state and the device's hardware. */
enum class CameraAccess { Granted, NotRequested, Denied, PermanentlyDenied, NoCamera }

/**
 * @property armed the camera decodes the next code only while armed; a miss disarms it for
 *   [ScannerViewModel.RESUME_DELAY_MS] so the same wrong code isn't read again at once.
 */
@Immutable
data class ScannerUiState(
    val status: ScanStatus = ScanStatus.Aiming,
    val armed: Boolean = true,
    val torchOn: Boolean = false,
)

sealed interface ScannerAction {
    /** Raw text of a decoded QR code. Never logged. */
    data class Decoded(val raw: String?) : ScannerAction
    data object ToggleTorch : ScannerAction
}

sealed interface ScannerEvent {
    data class DeviceScanned(val deviceId: String) : ScannerEvent
}
