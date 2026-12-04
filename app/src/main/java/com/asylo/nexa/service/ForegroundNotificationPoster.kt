// ForegroundNotificationPoster - When the messaging service (re)posts its notification, and when it needs a start.
package com.asylo.nexa.service

import com.asylo.nexa.core.domain.model.SessionState

/**
 * Decides when NexaMessagingService re-posts its foreground notification. The platform calls come
 * in as lambdas, so the rules are JVM-tested. The service calls it on the main thread only.
 *
 * - [onSession]: a session change re-posts only when the content changes (Standard <-> Ghost).
 * - [repost]: a start command while already in the foreground re-posts unchanged content too.
 *   If POST_NOTIFICATIONS was granted after startForeground, its post was hidden, and this shows it.
 * - Never for [SessionState.SignedOut]: sign-out stops the service, and a post racing that stop
 *   would leave an ongoing notification that no service owns.
 * - Never after [stop] (onDestroy, onTimeout, or a start with nobody to relay for or without the
 *   Nearby permissions), for the same reason.
 *
 * @param canPost false while POST_NOTIFICATIONS is denied (API 33+); nothing would show.
 * @param post posts [ForegroundNotificationContent]; returns false if the platform refused.
 */
class ForegroundNotificationPoster(
    private val canPost: () -> Boolean,
    private val post: (ForegroundNotificationContent) -> Boolean,
) {
    @Volatile private var stopping = false
    @Volatile private var shown: ForegroundNotificationContent? = null

    /** startForeground posted [content]. */
    fun onForegroundStarted(content: ForegroundNotificationContent) {
        shown = content
    }

    /** The service is going away: never post again. */
    fun stop() {
        stopping = true
    }

    /** Posts the content for [session] if it differs from what is shown. True when posted. */
    fun onSession(session: SessionState): Boolean = postFor(session, force = false)

    /** Posts the content for [session] even if it is what is shown. True when posted. */
    fun repost(session: SessionState): Boolean = postFor(session, force = true)

    private fun postFor(session: SessionState, force: Boolean): Boolean {
        if (stopping || session is SessionState.SignedOut) return false
        val content = ForegroundNotificationContent.forSession(session)
        if (!force && content == shown) return false
        if (!canPost() || !post(content)) return false
        shown = content
        return true
    }

    companion object {
        /**
         * Whether NexaApp must send the service a start command: it is not running, or it last
         * started without the notification permission that is granted now (the start re-posts).
         * Bounded: once sent with the permission, a running service needs no further start.
         */
        fun startCommandNeeded(running: Boolean, startedWithNotifications: Boolean, notificationsAllowed: Boolean): Boolean =
            !running || (notificationsAllowed && !startedWithNotifications)
    }
}
