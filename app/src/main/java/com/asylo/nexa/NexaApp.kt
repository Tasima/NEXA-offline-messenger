// Nexa - Application entry managing global services and lifecycle.
// Created by Thanyani Nemukumbini. Edited by Tasima Hapazari.
// Date: 2025-08-17
package com.asylo.nexa

import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.ProfileUtils
import com.asylo.nexa.data.crypto.LazySodiumPrimitives
import com.asylo.nexa.di.AppModule
import com.asylo.nexa.service.ForegroundNotificationPoster
import com.asylo.nexa.service.NexaMessagingService
import android.app.Application
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class NexaApp : Application() {

    companion object {
        private const val TAG = "NexaApplication"
        /** Advertised name when no profile name is available (never the phone model). */
        private const val FALLBACK_ADVERTISING_NAME = "NEXA"
        private lateinit var instance: NexaApp

        fun getInstance(): NexaApp = instance

        val currentDeviceID: String
            get() = instance.deviceID
    }

    private val coreLock = Any()
    @Volatile private var coreInitialized = false
    @Volatile private var messagingServiceStarted = false
    /** Whether POST_NOTIFICATIONS was granted when the service was last sent a start command. */
    @Volatile private var startedWithNotifications = false

    val deviceID: String by lazy {
        getSharedPreferences("NexaPrefs", MODE_PRIVATE).getString("DEVICE_ID", null)
            ?: UUID.randomUUID().toString().also { generatedId ->
                getSharedPreferences("NexaPrefs", MODE_PRIVATE).edit {
                    putString("DEVICE_ID", generatedId)
                }
                Log.d(TAG, "Generated a new device ID")
            }
    }

    // Instances are owned by AppModule; these aliases keep the lifecycle code below readable.
    private val keyManager get() = AppModule.keyManager
    private val databaseRepository get() = AppModule.databaseRepository
    private val sessionManager get() = AppModule.sessionManager
    private val nearbyService get() = AppModule.nearbyService
    private val dtnMessageManager get() = AppModule.dtnMessageManager
    private val appScope get() = AppModule.appScope

    init {
        instance = this
    }

    override fun onCreate() {
        super.onCreate()
        try {
            LazySodiumPrimitives.load()
        } catch (t: Throwable) {
            Log.e(TAG, "libsodium failed to load", t)
        }
        // Builds SessionController early, as before; it reads the persisted owner. Verifying the
        // account against the DB stays restore()'s job.
        runCatching { AppModule.sessionController }
            .onFailure { Log.e(TAG, "Unable to read the persisted owner", it) }
        // Reading deviceID still creates and persists it at start-up; only its value stays out of logcat.
        if (deviceID.isBlank()) Log.w(TAG, "Device ID is blank")
        Log.d(TAG, "Nexa Application created")
    }

    private fun initializeEncryption() {
        try {
            AppModule.encryptionService
            keyManager.initializeDeviceKeys()
            Log.d(TAG, "Encryption stack ready")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize encryption", e)
        }
    }

    /** The signed-in owner; [com.asylo.nexa.data.session.SessionController] is the source of truth. */
    private fun getActiveUserId(): String? = AppModule.sessionController.activeUserId.value

    private fun applyMessagingSecurityMode(mode: MessagingSecurityMode) {
        val requirement = if (mode == MessagingSecurityMode.REQUIRE_TRUSTED) {
            PeerVisibility.TRUSTED
        } else {
            PeerVisibility.OPEN
        }
        dtnMessageManager.updateDefaultVisibilityRequirement(requirement)
    }

    /**
     * Starts the foreground service once. A running service gets one more start only after the
     * notification permission was granted since its last start, so it shows its notification.
     */
    fun ensureMessagingServiceStarted() {
        // Tasima: centralised guard so every caller can safely assume the foreground service is running.
        val notificationsAllowed = NexaMessagingService.canPostNotifications(this)
        if (ForegroundNotificationPoster.startCommandNeeded(
                running = messagingServiceStarted,
                startedWithNotifications = startedWithNotifications,
                notificationsAllowed = notificationsAllowed,
            )
        ) {
            NexaMessagingService.start(this)
            messagingServiceStarted = true
            startedWithNotifications = notificationsAllowed
        }
    }

    fun stopMessagingService() {
        NexaMessagingService.stop(this)
        messagingServiceStarted = false
    }

    /** Called from the service's onDestroy so the next start is not skipped (C-A2.14). */
    fun onMessagingServiceDestroyed() {
        messagingServiceStarted = false
    }

    /**
     * One-time core setup, in this order: encryption, DTN attached to Nearby, the messaging engine
     * (which creates the single EnhancedMsgHandler) and only then `dtn.start()`, so no early bundle
     * reaches an unset callback. The persisted security mode is applied and then followed.
     */
    fun ensureCoreInitialized() {
        if (coreInitialized) return
        synchronized(coreLock) {
            if (coreInitialized) return
            initializeEncryption()
            try {
                nearbyService.attachDTNManager(dtnMessageManager)
                AppModule.messagingEngine
                dtnMessageManager.start()
                applyMessagingSecurityMode(sessionManager.getMessagingSecurityMode())
                appScope.launch {
                    sessionManager.messagingSecurityModeFlow.collect { applyMessagingSecurityMode(it) }
                }
                coreInitialized = true
                Log.d(TAG, "Core messaging stack initialized")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing core services", e)
            }
        }
    }

    /** Starts advertising and/or discovery. Requires [ensureCoreInitialized] (MeshController calls both). */
    fun startNearbyServices(advertise: Boolean = true, discover: Boolean = true) {
        if (!coreInitialized) {
            Log.w(TAG, "Services not initialized yet. Call ensureCoreInitialized() first.")
            return
        }
        appScope.launch {
            val advertisingName = resolveAdvertisingName()
            withContext(Dispatchers.Main) {
                try {
                    if (advertise) {
                        nearbyService.startAdvertising(
                            advertisingName,
                            onSuccess = { Log.d(TAG, "Nearby advertising started successfully") },
                            onFailure = { exception -> Log.e(TAG, "Failed to start nearby advertising", exception) }
                        )
                    }
                    if (discover) {
                        nearbyService.startDiscovery(
                            onSuccess = { Log.d(TAG, "Nearby discovery started successfully") },
                            onFailure = { exception -> Log.e(TAG, "Failed to start nearby discovery", exception) }
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error starting nearby services", e)
                }
            }
        }
    }

    private suspend fun resolveAdvertisingName(): String = try {
        databaseRepository.getCurrentUser()?.let { ProfileUtils.buildDisplayName(it) }
    } catch (t: Throwable) {
        Log.e(TAG, "Unable to determine local display name", t)
        null
    }?.takeIf { it.isNotBlank() } ?: FALLBACK_ADVERTISING_NAME

    fun isSystemReady(): Boolean = coreInitialized

    override fun onTerminate() {
        super.onTerminate()
        // Process exit only (never on sign-out): both calls cancel their scopes permanently.
        try {
            if (coreInitialized) {
                dtnMessageManager.stop()
                nearbyService.shutdown()
                coreInitialized = false
            }
            Log.d(TAG, "Nexa Application terminated")
        } catch (e: Exception) {
            Log.e(TAG, "Error during application termination", e)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Log.w(TAG, "System is low on memory")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Log.w(TAG, "Memory trim requested, level: $level")
        val ownerId = getActiveUserId()
        if (!ownerId.isNullOrBlank()) {
            appScope.launch(Dispatchers.IO) {
                runCatching {
                    databaseRepository.cleanupConversationCache(ownerId, deviceID)
                    databaseRepository.cleanupOldPeers(ownerId)
                }.onFailure { Log.w(TAG, "Scoped cache cleanup failed", it) }
            }
        }
    }
}
