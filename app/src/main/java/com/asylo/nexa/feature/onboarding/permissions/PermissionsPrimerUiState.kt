// PermissionsPrimerUiState - State and actions of the nearby-messaging permissions primer.
package com.asylo.nexa.feature.onboarding.permissions

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.permissions.PermissionStatus

/**
 * @property notifications null when the platform needs no runtime grant (below API 33).
 * @property bluetoothOn false only when Bluetooth is known to be off (unknown counts as on).
 * @property locationNeeded the system Location switch gates nearby discovery (API <= 30).
 */
@Immutable
data class PermissionsPrimerUiState(
    val firstRun: Boolean,
    val nearby: PermissionStatus = PermissionStatus.NotRequested,
    val notifications: PermissionStatus? = null,
    val bluetoothOn: Boolean = true,
    val locationNeeded: Boolean = false,
    val locationOn: Boolean = true,
) {
    val nearbyGranted: Boolean get() = nearby == PermissionStatus.Granted
    val showBluetoothOff: Boolean get() = !bluetoothOn
    val showLocationOff: Boolean get() = locationNeeded && !locationOn
}

sealed interface PermissionsPrimerAction {
    /** Pushed by the route on every resume and after each system dialog. */
    data class PermissionsChanged(
        val nearby: PermissionStatus,
        val notifications: PermissionStatus?,
    ) : PermissionsPrimerAction

    data object Continue : PermissionsPrimerAction
    data object ContinueWithoutNearby : PermissionsPrimerAction
    data object Back : PermissionsPrimerAction
}
