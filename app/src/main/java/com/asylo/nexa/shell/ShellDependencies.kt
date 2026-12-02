// ShellDependencies - The narrow set of domain dependencies the app shell needs (fakes in tests).
package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.di.FeatureDependencies
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything [NexaRoot] reads besides the session (which [AuthGateViewModel] owns). Built from the
 * same [FeatureDependencies] the routes use, so a Robolectric test that provides fakes through
 * `LocalFeatureDependencies` runs the real shell and the real routes over them.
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
        /** Production wiring is `from(AppModule)`; every AppModule getter is lazy. */
        fun from(features: FeatureDependencies): ShellDependencies = ShellDependencies(
            deviceStatus = features.deviceStatusRepository.status,
            connectivity = features.networkingRepository.connectivity,
            meshController = features.meshController,
            uiPreferences = features.uiPreferencesRepository,
            peerExists = { deviceId, owner ->
                features.networkingRepository.peerContacts.value.containsKey(deviceId) ||
                    runCatching { features.peerRepository.getPeerProfile(deviceId, owner) != null }
                        .getOrDefault(false)
            },
        )
    }
}
