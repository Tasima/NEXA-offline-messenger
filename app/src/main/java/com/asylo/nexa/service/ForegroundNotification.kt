// ForegroundNotification - What the mesh foreground notification says, and the notification itself.
package com.asylo.nexa.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget

/**
 * Copy and lock-screen visibility of the foreground notification (docs/ARCHITECTURE.md,
 * "Foreground service"). Pure, JVM-tested.
 *
 * @property textRes null shows the title alone.
 * @property visibility a `NotificationCompat.VISIBILITY_*` constant.
 */
data class ForegroundNotificationContent(
    @param:StringRes val titleRes: Int,
    @param:StringRes val textRes: Int?,
    val visibility: Int,
) {
    companion object {
        /** "NEXA is running" / "Relaying messages nearby"; a secure lock screen shows only the app name. */
        val Standard = ForegroundNotificationContent(
            titleRes = R.string.notification_foreground_title,
            textRes = R.string.notification_foreground_text,
            visibility = NotificationCompat.VISIBILITY_PRIVATE,
        )

        /** The title alone, hidden on a secure lock screen: names no Ghost, contact or message. */
        val Neutral = ForegroundNotificationContent(
            titleRes = R.string.notification_foreground_title,
            textRes = null,
            visibility = NotificationCompat.VISIBILITY_SECRET,
        )

        /**
         * - Standard account: [Standard].
         * - Ghost: [Neutral].
         * - Loading (a sticky restart before the session is restored) and SignedOut: [Neutral],
         *   because the account could be a Ghost and nothing is relayed for anyone else. The
         *   service never posts for SignedOut (it is being stopped; see ForegroundNotificationPoster).
         */
        fun forSession(session: SessionState): ForegroundNotificationContent = when (session) {
            is SessionState.SignedIn -> when (session.account.type) {
                AccountType.STANDARD -> Standard
                AccountType.GHOST -> Neutral
            }
            SessionState.Loading, SessionState.SignedOut -> Neutral
        }
    }
}

/** Builds the foreground notification; its tap opens Conversations in MainActivity. */
object ForegroundNotification {
    const val CHANNEL_ID = "nexa-messaging"
    const val NOTIFICATION_ID = 73421

    /** One request code per deep-link target, so FLAG_UPDATE_CURRENT never mixes their extras. */
    private const val REQUEST_CONVERSATIONS = 1

    fun build(context: Context, content: ForegroundNotificationContent): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(content.titleRes))
            .apply { content.textRes?.let { setContentText(context.getString(it)) } }
            .setVisibility(content.visibility)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentIntent(contentIntent(context))
            .build()

    /**
     * Opens MainActivity through [NotificationRoute] (validated again on arrival). AuthGateViewModel
     * applies the link only after sign-in (a tap during a cold start's Loading waits for it) and
     * drops it while signed out, so a signed-out tap lands on onboarding.
     */
    fun contentIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CONVERSATIONS,
        NotificationRoute.intentFor(context, NotificationTarget.Conversations)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
