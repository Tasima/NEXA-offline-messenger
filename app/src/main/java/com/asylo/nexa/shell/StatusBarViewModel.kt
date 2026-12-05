// StatusBarViewModel - Session-scoped source of the GlobalStatusBar state.
package com.asylo.nexa.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.designsystem.component.statusbar.StatusBarState
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Combines device status, transport connectivity, mesh status and the Nearby permission state
 * through [StatusBarMapper]. Lives in the signed-in user's ViewModelStore, so [ghost] is fixed.
 * The permission state is pushed in by the shell, which re-checks it on every resume.
 */
class StatusBarViewModel(
    deviceStatus: StateFlow<DeviceStatus>,
    connectivity: StateFlow<ConnectivityState>,
    meshStatus: StateFlow<MeshStatus>,
    nearbyPermissionsGranted: Boolean,
    private val ghost: Boolean,
) : ViewModel() {

    private val permissionGranted = MutableStateFlow(nearbyPermissionsGranted)

    val state: StateFlow<StatusBarState> =
        combine(deviceStatus, connectivity, meshStatus, permissionGranted) { device, link, mesh, granted ->
            StatusBarMapper.map(device, link, mesh, granted, ghost)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StatusBarMapper.map(
                deviceStatus.value,
                connectivity.value,
                meshStatus.value,
                nearbyPermissionsGranted,
                ghost,
            ),
        )

    fun onNearbyPermissionChanged(granted: Boolean) {
        permissionGranted.value = granted
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(deps: ShellDependencies, nearbyPermissionsGranted: Boolean, ghost: Boolean) =
            viewModelFactory {
                initializer {
                    StatusBarViewModel(
                        deviceStatus = deps.deviceStatus,
                        connectivity = deps.connectivity,
                        meshStatus = deps.meshController.status,
                        nearbyPermissionsGranted = nearbyPermissionsGranted,
                        ghost = ghost,
                    )
                }
            }
    }
}
