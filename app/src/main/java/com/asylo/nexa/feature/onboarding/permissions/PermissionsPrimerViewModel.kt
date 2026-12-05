// PermissionsPrimerViewModel - Permission and radio state of the primer; marks the primer done.
package com.asylo.nexa.feature.onboarding.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.core.permissions.PermissionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Combines the runtime-permission statuses (pushed in by the route, which owns the Activity-bound
 * permission launchers) with Bluetooth / Location state from [DeviceStatusRepository].
 *
 * - Once Nearby is granted, the mesh is started (idempotent; the shell's MeshAutoStart agrees).
 * - The primer is marked done on every way out: Continue, Continue without nearby, Back, and, as
 *   a safety net for system / predictive Back, when the ViewModel is cleared (entry popped).
 */
class PermissionsPrimerViewModel(
    deviceStatusRepository: DeviceStatusRepository,
    private val meshController: MeshController,
    private val uiPreferences: UiPreferencesRepository,
    firstRun: Boolean,
    locationNeeded: Boolean,
) : ViewModel() {

    private val permissions = MutableStateFlow(
        PermissionsPrimerUiState(firstRun = firstRun, locationNeeded = locationNeeded),
    )
    private var meshStartRequested = false

    val state: StateFlow<PermissionsPrimerUiState> =
        combine(permissions, deviceStatusRepository.status) { base, device -> base.withDevice(device) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = permissions.value.withDevice(deviceStatusRepository.status.value),
            )

    fun onAction(action: PermissionsPrimerAction) {
        when (action) {
            is PermissionsPrimerAction.PermissionsChanged -> {
                permissions.value = permissions.value.copy(
                    nearby = action.nearby,
                    notifications = action.notifications,
                )
                if (action.nearby == PermissionStatus.Granted && !meshStartRequested) {
                    meshStartRequested = true
                    meshController.ensureStarted()
                }
            }
            PermissionsPrimerAction.Continue,
            PermissionsPrimerAction.ContinueWithoutNearby,
            PermissionsPrimerAction.Back,
            -> markDone()
        }
    }

    private fun markDone() {
        if (!uiPreferences.permissionsPrimerDone.value) uiPreferences.setPermissionsPrimerDone(true)
    }

    override fun onCleared() {
        markDone()
    }

    private fun PermissionsPrimerUiState.withDevice(device: DeviceStatus) = copy(
        bluetoothOn = device.bluetoothEnabled != false,
        locationOn = device.locationEnabled != false,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
