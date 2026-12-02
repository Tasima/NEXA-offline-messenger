// AppModule - Manual dependency wiring: the single owner of app-wide data-layer singletons.
package com.asylo.nexa.di

import android.content.Context
import android.util.Log
import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.data.crypto.EncryptionService
import com.asylo.nexa.data.crypto.KeyManager
import com.asylo.nexa.data.device.AndroidDeviceStatusRepository
import com.asylo.nexa.data.local.EncryptedGhostCredentialStore
import com.asylo.nexa.data.local.GhostCredentialStore
import com.asylo.nexa.data.local.SessionManager
import com.asylo.nexa.data.local.UiPreferences
import com.asylo.nexa.data.messaging.DtnOutboundTransport
import com.asylo.nexa.data.messaging.EnhancedMsgHandler
import com.asylo.nexa.data.messaging.MessageCenter
import com.asylo.nexa.data.messaging.MessagingEngine
import com.asylo.nexa.data.messaging.RepositoryConversationStore
import com.asylo.nexa.data.network.dtn.DTNMessageManager
import com.asylo.nexa.data.network.nearby.NearbyService
import com.asylo.nexa.data.repository.DatabaseRepository
import com.asylo.nexa.data.session.SessionController
import com.asylo.nexa.shell.NexaAppMeshHost
import com.asylo.nexa.shell.NexaMeshController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Feature screens depend on the domain interfaces exposed here; the data layer and the
 * app shell may use the concrete classes. Every member is lazy, so nothing is built
 * before it is first needed, and the context always comes from the running [NexaApp].
 */
object AppModule : FeatureDependencies {

    private const val TAG = "AppModule"

    /**
     * Nearby Connections service id. Must never change: devices only discover peers that
     * advertise the same id, so altering it splits old and new builds apart.
     */
    const val NEARBY_SERVICE_ID = "com.example.nexausingnearby.SERVICE_ID"

    /** Folder of shared QR images (FileProvider `shared_images`). */
    private const val SHARE_CACHE_DIR = "images"

    private val context: Context
        get() = NexaApp.getInstance().applicationContext

    /** Process-wide scope for work that must outlive a screen (sends, sign-out, observers). */
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val deviceIdProvider: () -> String = { NexaApp.currentDeviceID }

    // --- Concrete data-layer instances (data layer and app shell only) ---

    val encryptionService: EncryptionService by lazy { EncryptionService() }

    val keyManager: KeyManager by lazy { KeyManager(context) }

    val databaseRepository: DatabaseRepository by lazy { DatabaseRepository(context) }

    val sessionManager: SessionManager by lazy { SessionManager(context) }

    val ghostCredentialStore: GhostCredentialStore by lazy { EncryptedGhostCredentialStore(context) }

    val uiPreferences: UiPreferences by lazy { UiPreferences(context) }

    val nearbyService: NearbyService by lazy {
        NearbyService(
            context = context,
            serviceId = NEARBY_SERVICE_ID,
            deviceIdProvider = deviceIdProvider,
            activeUserIdProvider = { sessionController.activeUserId.value },
            // N1: one KeyManager and one DatabaseRepository for the whole process.
            keyManager = keyManager,
            databaseRepository = databaseRepository
        ).also { Log.d(TAG, "NearbyService created (not started yet)") }
    }

    val dtnMessageManager: DTNMessageManager by lazy {
        DTNMessageManager(context, nearbyService, databaseRepository, NexaApp.currentDeviceID)
            .also { Log.d(TAG, "DTNMessageManager created (not started yet)") }
    }

    /** The only handler: it owns the DTN receive callbacks (single slot). Built by [messagingEngine]. */
    private val enhancedMsgHandler: EnhancedMsgHandler by lazy {
        EnhancedMsgHandler(
            dtnManager = dtnMessageManager,
            deviceId = NexaApp.currentDeviceID,
            keyManager = keyManager,
            encryptionService = encryptionService
        )
    }

    /** Created eagerly by NexaApp core init, before `dtnMessageManager.start()`. */
    val messagingEngine: MessagingEngine by lazy {
        val handler = enhancedMsgHandler
        MessagingEngine(
            deviceId = deviceIdProvider,
            activeOwner = sessionController.activeUserId,
            store = RepositoryConversationStore(databaseRepository),
            transport = DtnOutboundTransport(handler, dtnMessageManager),
            peerKeyPresent = { peer -> keyManager.getPeerPublicKey(peer) != null },
            peerVisibility = { peer, owner -> databaseRepository.getPeerProfile(peer, owner)?.visibility },
            securityMode = sessionManager.messagingSecurityModeFlow,
            centerFactory = { owner ->
                MessageCenter.create(
                    deviceId = NexaApp.currentDeviceID,
                    ownerUserId = owner,
                    repository = databaseRepository,
                    enhancedMsgHandler = handler
                )
            },
            appScope = appScope
        ).also { Log.d(TAG, "MessagingEngine created") }
    }

    val sessionController: SessionController by lazy {
        SessionController(
            accounts = databaseRepository,
            settings = sessionManager,
            identity = keyManager,
            messages = databaseRepository,
            peers = databaseRepository,
            ghostStore = ghostCredentialStore,
            uiPrefs = uiPreferences,
            deviceId = deviceIdProvider,
            deviceFingerprint = { KeyFingerprint.ofOrNull(keyManager.getDevicePublicKey()) },
            onActiveUserChanged = { owner -> nearbyService.onActiveOwnerChanged(owner) },
            onSignedIn = { nexaMeshController.ensureStarted() },
            onSignedOut = { nexaMeshController.stopForSignOut() },
            clearShareCache = { File(context.cacheDir, SHARE_CACHE_DIR).deleteRecursively() },
            resetLegacyTrust = { databaseRepository.resetLegacyTrust() },
            scope = appScope
        )
    }

    val deviceStatusRepo: AndroidDeviceStatusRepository by lazy { AndroidDeviceStatusRepository(context, appScope) }

    val nexaMeshController: NexaMeshController by lazy {
        NexaMeshController(NexaAppMeshHost(NexaApp.getInstance()), appScope)
    }

    // --- Domain-facing views (what feature screens should use) ---

    override val accountRepository: AccountRepository get() = databaseRepository
    override val peerRepository: PeerRepository get() = databaseRepository
    override val messageRepository: MessageRepository get() = databaseRepository
    override val settingsRepository: SettingsRepository get() = sessionManager
    override val identityRepository: IdentityRepository get() = keyManager
    override val networkingRepository: NetworkingRepository get() = nearbyService
    override val sessionRepository: SessionRepository get() = sessionController
    override val messagingRepository: MessagingRepository get() = messagingEngine
    override val deviceStatusRepository: DeviceStatusRepository get() = deviceStatusRepo
    override val meshController: MeshController get() = nexaMeshController
    override val uiPreferencesRepository: UiPreferencesRepository get() = uiPreferences
}
