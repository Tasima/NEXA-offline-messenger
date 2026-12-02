// ShellDependencies - The narrow set of domain dependencies the app shell needs (fakes in tests).
package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.di.AppModule
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything [NexaRoot] reads besides the session (which [AuthGateViewModel] owns). Keeping it
 * narrow lets Robolectric tests run the real shell over fakes, without touching [AppModule].
 *
 * @property peerExists whether a deep-linked peer is known to the signed-in user.
 */
class ShellDependencies(
    val deviceStatus: StateFlow<DeviceStatus>,
    val connectivity: StateFlow<ConnectivityState>,
    val meshController: MeshController,
    val uiPreferences: UiPreferencesRepository,
    val peerExists: suspend (deviceId: String, ownerUserId: String) -> Boolean,
) {
    companion object {
        /** Production wiring; every getter is lazy in [AppModule]. */
        fun fromAppModule(): ShellDependencies = ShellDependencies(
            deviceStatus = AppModule.deviceStatusRepository.status,
            connectivity = AppModule.networkingRepository.connectivity,
            meshController = AppModule.meshController,
            uiPreferences = AppModule.uiPreferencesRepository,
            peerExists = { deviceId, owner ->
                AppModule.networkingRepository.peerContacts.value.containsKey(deviceId) ||
                    runCatching { AppModule.peerRepository.getPeerProfile(deviceId, owner) != null }
                        .getOrDefault(false)
            },
        )
    }
}
