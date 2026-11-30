// NexaMessagingService - Foreground service keeping the mesh alive; messaging itself lives in MessagingEngine.
// Created by Tasima Hapazari. Edited by Thanyani Nemukumbini.
// Date: 2025-08-21
package com.asylo.nexa.service

import com.asylo.nexa.di.AppModule
import com.asylo.nexa.NexaApp
import com.asylo.nexa.core.domain.model.MessageEntity
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.permissions.PermissionUtils
import com.asylo.nexa.feature.conversations.ChatsActivity
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.asylo.nexa.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class NexaMessagingService : LifecycleService() {

    companion object {
        private const val TAG = "NexaMessagingService"
        private const val CHANNEL_ID = "nexa-messaging"
        private const val NOTIFICATION_ID = 73421

        fun start(context: Context) {
            // Tasima: expose a single entry point so activities do not accidentally spin multiple services.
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

    inner class MessagingBinder : Binder() {
        fun getService(): NexaMessagingService = this@NexaMessagingService
    }

    data class MessageDispatch(
        val conversationId: String,
        val entity: MessageEntity
    )

    private val binder = MessagingBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchFlow = MutableSharedFlow<MessageDispatch>(extraBufferCapacity = 64)
    private val engine get() = AppModule.messagingEngine
    private var activeConversationId: String? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        val messaging = engine
        serviceScope.launch {
            // Legacy binder stream (ChatActivity) until the Compose cutover.
            messaging.messageEvents.collect { entity ->
                dispatchFlow.emit(MessageDispatch(deriveConversationId(NexaApp.currentDeviceID, entity), entity))
            }
        }
        startForegroundIfNeeded()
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

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return binder
    }

    /** Android 15 dataSync time limit reached: stop cleanly instead of being killed. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout (type $fgsType); stopping")
        stopSelf()
    }

    override fun onDestroy() {
        // Siyabonga: drop collectors when service dies so UI stops observing stale flows.
        serviceScope.cancel()
        NexaApp.getInstance().onMessagingServiceDestroyed()
        super.onDestroy()
    }

    /** Returns false when Android refused the foreground start; the service then stops itself. */
    private fun startForegroundIfNeeded(): Boolean {
        if (foregroundStarted) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Created on every start so name and description follow the current resources.
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_messaging_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_messaging_description)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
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

    private fun buildNotification(): Notification {
        // Retargeted to the Compose conversations route at the cutover phase.
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, ChatsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_foreground_title))
            .setContentText(getString(R.string.notification_foreground_body_idle))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun deriveConversationId(deviceId: String, entity: MessageEntity): String {
        val sender = entity.senderID
        val receiver = entity.receiverID
        return when (deviceId) {
            sender -> receiver
            receiver -> sender
            else -> sender.ifBlank { receiver }
        }
    }

    // --- Legacy binder API (ChatActivity), delegating to MessagingEngine until the cutover ---

    fun messageStream(): SharedFlow<MessageDispatch> = dispatchFlow.asSharedFlow()

    fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
    }

    fun requireTrustedMessaging(): Boolean {
        val mode = NexaApp.getInstance().getMessagingSecurityMode()
        return mode == MessagingSecurityMode.REQUIRE_TRUSTED
    }

    /** [requireTrusted] is ignored: the engine always follows the persisted security mode. */
    @Suppress("UNUSED_PARAMETER")
    fun sendTextMessage(receiverId: String, message: String, requireTrusted: Boolean) {
        val messaging = engine
        AppModule.appScope.launch {
            val result = messaging.sendText(receiverId, message)
            if (result is SendResult.Failed) {
                Log.w(TAG, "Message to $receiverId not sent: ${result.reason}")
            }
        }
    }

    suspend fun getConversationHistory(peerId: String): List<StoredMessageEntity> =
        engine.conversationHistory(peerId)
}
