// NexaAppMeshHost - Production MeshHost: delegates to NexaApp and the shared Nearby service.
package com.asylo.nexa.shell

import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.permissions.PermissionUtils
import com.asylo.nexa.di.AppModule

class NexaAppMeshHost(private val app: NexaApp) : MeshHost {
    /** Also false after a process restart for an account restore() will not sign back in. */
    override fun isSignedIn(): Boolean = AppModule.sessionController.meshOwner() != null

    override fun hasMeshPermissions(): Boolean =
        PermissionUtils.hasAllPermissions(app, PermissionUtils.getNearbyPermissions())

    override fun ensureCoreInitialized() = app.ensureCoreInitialized()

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
}
