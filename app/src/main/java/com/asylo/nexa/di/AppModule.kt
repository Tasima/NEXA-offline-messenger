// AppModule - Manual dependency wiring: the single owner of app-wide data-layer singletons.
package com.asylo.nexa.di

import android.content.Context
import android.util.Log
import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.data.crypto.EncryptionService
import com.asylo.nexa.data.crypto.KeyManager
import com.asylo.nexa.data.local.SessionManager
import com.asylo.nexa.data.network.dtn.DTNMessageManager
import com.asylo.nexa.data.network.nearby.NearbyService
import com.asylo.nexa.data.repository.DatabaseRepository

/**
 * Feature screens depend on the domain interfaces exposed here; the data layer and the
 * app shell may use the concrete classes. Every member is lazy, so nothing is built
 * before it is first needed, and the context always comes from the running [NexaApp].
 */
object AppModule {

    private const val TAG = "AppModule"

    /**
     * Nearby Connections service id. Must never change: devices only discover peers that
     * advertise the same id, so altering it splits old and new builds apart.
     */
    const val NEARBY_SERVICE_ID = "com.example.nexausingnearby.SERVICE_ID"

    private val context: Context
        get() = NexaApp.getInstance().applicationContext

    // --- Concrete data-layer instances (data layer and app shell only) ---

    val encryptionService: EncryptionService by lazy { EncryptionService() }

    val keyManager: KeyManager by lazy { KeyManager(context) }

    val databaseRepository: DatabaseRepository by lazy { DatabaseRepository(context) }

    val sessionManager: SessionManager by lazy { SessionManager(context) }

    val nearbyService: NearbyService by lazy {
        NearbyService(
            context = context,
            serviceId = NEARBY_SERVICE_ID,
            deviceIdProvider = { NexaApp.currentDeviceID },
            activeUserIdProvider = { NexaApp.getInstance().getActiveUserId() }
        ).also { Log.d(TAG, "NearbyService created (not started yet)") }
    }

    val dtnMessageManager: DTNMessageManager by lazy {
        DTNMessageManager(context, nearbyService, databaseRepository, NexaApp.currentDeviceID)
            .also { Log.d(TAG, "DTNMessageManager created (not started yet)") }
    }

    // --- Domain-facing views (what feature screens should use) ---

    val accountRepository: AccountRepository get() = databaseRepository
    val peerRepository: PeerRepository get() = databaseRepository
    val messageRepository: MessageRepository get() = databaseRepository
    val settingsRepository: SettingsRepository get() = sessionManager
    val identityRepository: IdentityRepository get() = keyManager
    val networkingRepository: NetworkingRepository get() = nearbyService
}
