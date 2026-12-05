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

        /** False on API 33+ while POST_NOTIFICATIONS is denied: a posted notification would not show. */
        fun canPostNotifications(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var foregroundStarted = false
    private var followingSession = false

    /** What the notification shows follows the session; see [ForegroundNotificationPoster]. */
    private val poster = ForegroundNotificationPoster(
        canPost = { canPostNotifications(this) },
        post = ::post,
    )

    override fun onCreate() {
        super.onCreate()
        // The engine owns the DTN receive callbacks: make sure it exists while the service runs.
        AppModule.messagingEngine
        startForegroundIfNeeded()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val alreadyForeground = foregroundStarted
        if (!startForegroundIfNeeded()) {
            return START_NOT_STICKY
        }
        // The mesh runs only for someone signed in or, after a process restart (a sticky restart
        // without any UI, C-A2.4), for the account restore() will sign back in. Nobody: stop.
        val sessions = AppModule.sessionController
        if (sessions.meshOwner() == null) {
            Log.i(TAG, "Nobody signed in to relay for; stopping")
            if (stopSelfResult(startId)) poster.stop()
            return START_NOT_STICKY
        }
        // No radio runs without the Nearby permissions (e.g. a sticky restart after one was
        // revoked): stop instead of spending the dataSync budget on a relay that relays nothing.
        // Once they are granted, the mesh controller's start sends a new start command.
        if (!PermissionUtils.hasAllPermissions(this, PermissionUtils.getNearbyPermissions())) {
            Log.i(TAG, "Nearby permissions missing; nothing to relay with, stopping")
            if (stopSelfResult(startId)) poster.stop()
            return START_NOT_STICKY
        }
        // Every start re-posts: the first repeats startForeground's post (unseen, it alerts once),
        // and a later one (e.g. after a notification grant) shows the notification again.
        if (alreadyForeground) poster.repost(sessions.session.value)
        AppModule.meshController.ensureStarted()
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    /**
     * Android 15 dataSync time limit reached: stop cleanly instead of being killed, and tell the
     * mesh controller, so the screens say the relay is paused instead of showing it Running.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        poster.stop()
        Log.w(TAG, "Foreground service timeout (type $fgsType); stopping")
        stopSelf()
        AppModule.nexaMeshController.onRelayServiceTimedOut()
    }

    override fun onDestroy() {
        poster.stop()
        serviceScope.cancel()
        NexaApp.getInstance().onMessagingServiceDestroyed()
        super.onDestroy()
    }

    /**
     * Re-posts the notification when the session changes its content (Standard <-> Ghost). Runs
     * on the main thread, so it is ordered with the system's stop, onTimeout and onDestroy.
     */
    private fun followSession() {
        if (followingSession) return
        followingSession = true
        serviceScope.launch(Dispatchers.Main.immediate) {
            AppModule.sessionRepository.session.collect { poster.onSession(it) }
        }
    }

    private fun post(content: ForegroundNotificationContent): Boolean = try {
        NotificationManagerCompat.from(this)
            .notify(ForegroundNotification.NOTIFICATION_ID, ForegroundNotification.build(this, content))
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Unable to update the foreground notification", e)
        false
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
            poster.onForegroundStarted(content)
            foregroundStarted = true
            // Wherever the foreground start succeeds (onCreate or a later start's retry).
            followSession()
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
