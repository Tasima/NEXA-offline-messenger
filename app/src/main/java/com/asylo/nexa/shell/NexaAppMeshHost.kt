// NexaAppMeshHost - Production MeshHost: delegates to NexaApp and the shared Nearby service.
package com.asylo.nexa.shell

import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.permissions.PermissionUtils
import com.asylo.nexa.di.AppModule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class NexaAppMeshHost(private val app: NexaApp) : MeshHost {
    /** Also false after a process restart for an account restore() will not sign back in. */
    override fun isSignedIn(): Boolean = AppModule.sessionController.meshOwner() != null

    override fun hasMeshPermissions(): Boolean =
        PermissionUtils.hasAllPermissions(app, PermissionUtils.getNearbyPermissions())

    /**
     * NexaApp logs and swallows a core set-up error, and then won't start the radios; failing here
     * makes the controller report Failed at once instead of waiting out the start timeout.
     */
    override fun ensureCoreInitialized() {
        app.ensureCoreInitialized()
        check(app.isSystemReady()) { MeshPhase.REASON_CORE_FAILED }
    }

    override fun startRadios(advertise: Boolean, discover: Boolean) =
        app.startNearbyServices(advertise = advertise, discover = discover)

    override fun stopAdvertising() {
        if (app.isSystemReady()) AppModule.nearbyService.stopAdvertising()
    }

    override fun stopDiscovery() {
        if (app.isSystemReady()) AppModule.nearbyService.stopDiscovery()
    }

    override fun disconnectAll() {
        if (app.isSystemReady()) AppModule.nearbyService.disconnectAll()
    }

    override fun disconnectDevice(deviceId: String) {
        AppModule.nearbyService.resolveEndpoint(deviceId)?.let(AppModule.nearbyService::disconnectFromEndpoint)
    }

    override fun ensureMessagingService() = app.ensureMessagingServiceStarted()

    override fun stopMessagingService() = app.stopMessagingService()

    /** Nearby publishes advertising/discovery success here once its start task completes. */
    override val connectivity: StateFlow<ConnectivityState>
        get() = AppModule.nearbyService.connectivity

    /** Nearby emits AdvertisingFailed / DiscoveryFailed here when a start task fails. */
    override val transportEvents: Flow<NetworkingEvent>
        get() = AppModule.nearbyService.events
}
