// NexaMessagingService - Foreground service keeping the mesh alive; messaging itself lives in MessagingEngine.
// Created by Tasima Hapazari. Edited by Thanyani Nemukumbini.
// Date: 2025-08-21
package com.asylo.nexa.service

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.asylo.nexa.NexaApp
import com.asylo.nexa.R
import com.asylo.nexa.core.permissions.PermissionUtils
import com.asylo.nexa.di.AppModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Not bindable: screens reach messaging through MessagingRepository (AppModule.messagingEngine). */
class NexaMessagingService : LifecycleService() {

    companion object {
        private const val TAG = "NexaMessagingService"

        fun start(context: Context) {
            // Tasima: expose a single entry point so callers do not accidentally spin multiple services.
            val intent = Intent(context.applicationContext, NexaMessagingService::class.java)
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: IllegalStateException) {
                // Includes ForegroundServiceStartNotAllowedException (API 31+) from the background.
                Log.w(TAG, "Foreground service start not allowed right now", e)
            }
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(Intent(context.applicationContext, NexaMessagingService::class.java))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var foregroundStarted = false

    /** What the posted notification shows; it follows the session (Standard, Ghost, signed out). */
    @Volatile private var shownContent: ForegroundNotificationContent? = null

    override fun onCreate() {
        super.onCreate()
        // The engine owns the DTN receive callbacks: make sure it exists while the service runs.
        AppModule.messagingEngine
        if (startForegroundIfNeeded()) followSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!startForegroundIfNeeded()) {
            return START_NOT_STICKY
        }
        // Sticky restart without any UI (C-A2.4): bring the mesh back for a signed-in user.
        val signedIn = AppModule.sessionController.activeUserId.value != null
        if (signedIn && PermissionUtils.hasAllPermissions(this, PermissionUtils.getNearbyPermissions())) {
            AppModule.meshController.ensureStarted()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    /** Android 15 dataSync time limit reached: stop cleanly instead of being killed. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout (type $fgsType); stopping")
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        NexaApp.getInstance().onMessagingServiceDestroyed()
        super.onDestroy()
    }

    /** Re-posts the notification whenever its content changes (Standard <-> Ghost, sign-out). */
    private fun followSession() {
        serviceScope.launch {
            AppModule.sessionRepository.session
                .map(ForegroundNotificationContent::forSession)
                .distinctUntilChanged()
                .collect(::repost)
        }
    }

    private fun repost(content: ForegroundNotificationContent) {
        if (content == shownContent) return
        // API 33+: without POST_NOTIFICATIONS the shade shows nothing, so there is nothing to update.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(this)
                .notify(ForegroundNotification.NOTIFICATION_ID, ForegroundNotification.build(this, content))
            shownContent = content
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to update the foreground notification", e)
        }
    }

    /** Returns false when Android refused the foreground start; the service then stops itself. */
    private fun startForegroundIfNeeded(): Boolean {
        if (foregroundStarted) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Created on every start so name and description follow the current resources.
            val channel = NotificationChannel(
                ForegroundNotification.CHANNEL_ID,
                getString(R.string.notification_channel_messaging_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_messaging_description)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val content = ForegroundNotificationContent.forSession(AppModule.sessionRepository.session.value)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        return try {
            ServiceCompat.startForeground(
                this,
                ForegroundNotification.NOTIFICATION_ID,
                ForegroundNotification.build(this, content),
                type
            )
            shownContent = content
            foregroundStarted = true
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Foreground start not allowed; stopping service", e)
            } else {
                Log.e(TAG, "Unable to enter the foreground", e)
            }
            stopSelf()
            false
        }
    }
}
