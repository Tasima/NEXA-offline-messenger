// ControlPanelViewModel - "Connectivity & power": mesh toggles, connected phones, power, relay summary.
package com.asylo.nexa.feature.controlpanel

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Connectivity & power (blueprint 5.13). The Visible / Scanning toggles set the mesh pause flags,
 * which live for this app session only. Restart radios asks first, then runs
 * `MeshController.restartAll()` (stop advertising and discovery, short pause, start again).
 *
 * @param locationRequired true on API <= 30, where discovery needs the location provider.
 */
class ControlPanelViewModel(
    private val networking: NetworkingRepository,
    private val mesh: MeshController,
    deviceStatus: DeviceStatusRepository,
    messaging: MessagingRepository,
    private val selfDeviceId: () -> String,
    nearbyPermissionGranted: Boolean,
    locationRequired: Boolean,
) : ViewModel() {

    private data class LocalState(
        val confirmRestart: Boolean = false,
        val restarting: Boolean = false,
        val disconnecting: Set<String> = emptySet(),
    )

    private val permission = MutableStateFlow(nearbyPermissionGranted)
    private val local = MutableStateFlow(LocalState())

    private val _events = Channel<ControlPanelEvent>(Channel.BUFFERED)
    val events: Flow<ControlPanelEvent> = _events.receiveAsFlow()

    /** Owner-scoped by the data layer: another account's bundles only add to the carried count. */
    private val relayQueue: Flow<RelayQueueSnapshot> = messaging.relayQueue
        .onStart { emit(RelayQueueSnapshot()) }
        .catch { emit(RelayQueueSnapshot()) }

    private val transport = combine(networking.connectivity, networking.discoveredPeers, networking.peerContacts) { link, d, c ->
        ControlPanelInputs(link = link, discovered = d, contacts = c)
    }

    val state: StateFlow<ControlPanelUiState> = combine(
        transport,
        mesh.status,
        deviceStatus.status,
        combine(relayQueue, permission, ::Pair),
        local,
    ) { base, meshStatus, device, (queue, granted), ui ->
        val inputs = base.copy(
            mesh = meshStatus,
            device = device,
            queue = queue,
            permissionGranted = granted,
            selfDeviceId = selfDeviceId(),
            locationRequired = locationRequired,
        )
        ControlPanelMapper.map(inputs).copy(
            confirmRestart = ui.confirmRestart,
            restarting = ui.restarting,
            disconnecting = ui.disconnecting,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ControlPanelUiState())

    fun onAction(action: ControlPanelAction) {
        when (action) {
            is ControlPanelAction.SetVisible -> mesh.setAdvertisingPaused(!action.visible)
            is ControlPanelAction.SetScanning -> mesh.setDiscoveryPaused(!action.scanning)
            is ControlPanelAction.Disconnect -> disconnect(action.key)
            ControlPanelAction.RequestRestart -> local.update { it.copy(confirmRestart = true) }
            ControlPanelAction.DismissRestart -> local.update { it.copy(confirmRestart = false) }
            ControlPanelAction.ConfirmRestart -> restart()
            is ControlPanelAction.PermissionChanged -> permission.value = action.granted
        }
    }

    private fun disconnect(key: String) {
        val peer = state.value.connected.firstOrNull { it.key == key } ?: return
        if (key in local.value.disconnecting) return
        local.update { it.copy(disconnecting = it.disconnecting + key) }
        viewModelScope.launch {
            try {
                val deviceId = peer.deviceId
                val endpointId = peer.endpointId
                when {
                    deviceId != null -> mesh.disconnect(deviceId)
                    endpointId != null -> networking.disconnectFromEndpoint(endpointId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message(R.string.control_error_disconnect)
            } finally {
                local.update { it.copy(disconnecting = it.disconnecting - key) }
            }
        }
    }

    private fun restart() {
        if (local.value.restarting) return
        local.update { it.copy(confirmRestart = false, restarting = true) }
        viewModelScope.launch {
            try {
                mesh.restartAll()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message(R.string.control_error_restart)
            } finally {
                local.update { it.copy(restarting = false) }
            }
        }
    }

    private fun message(@StringRes res: Int) {
        _events.trySend(ControlPanelEvent.ShowMessage(UiText.Res(res)))
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
