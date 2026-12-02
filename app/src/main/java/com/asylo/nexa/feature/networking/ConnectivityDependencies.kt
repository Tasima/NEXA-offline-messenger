// ConnectivityDependencies - Domain dependencies of the Nearby, Connectivity & power and relay queue routes.
package com.asylo.nexa.feature.networking

import androidx.annotation.VisibleForTesting
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.di.AppModule

// TODO(P5-merge): every P5 route rendered by NexaRootTest needs this kind of seam. Replace it with one
//  shared mechanism (e.g. a feature-dependencies CompositionLocal provided by NexaRoot, or fields on
//  ShellDependencies) and delete this object.
/**
 * Where the three connectivity routes get their domain dependencies: [AppModule] in production.
 *
 * Shell Robolectric tests (which render the real routes through `NexaRoot`) swap in fakes with
 * [override] and restore production wiring with [reset]: the real graph loads libsodium's native
 * library, which JVM tests don't have. ViewModels still receive plain domain interfaces.
 */
object ConnectivityDependencies {

    /** The set of providers; every one is read lazily, when a ViewModel is first created. */
    class Providers(
        val networking: () -> NetworkingRepository = { AppModule.networkingRepository },
        val mesh: () -> MeshController = { AppModule.meshController },
        val deviceStatus: () -> DeviceStatusRepository = { AppModule.deviceStatusRepository },
        val messaging: () -> MessagingRepository = { AppModule.messagingRepository },
        val uiPreferences: () -> UiPreferencesRepository = { AppModule.uiPreferencesRepository },
        val selfDeviceId: () -> String = { AppModule.deviceIdProvider() },
    )

    @Volatile
    var current: Providers = Providers()
        private set

    @VisibleForTesting
    fun override(providers: Providers) {
        current = providers
    }

    @VisibleForTesting
    fun reset() {
        current = Providers()
    }
}
