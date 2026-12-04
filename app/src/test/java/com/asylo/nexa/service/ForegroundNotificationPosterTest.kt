package com.asylo.nexa.service

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM: when the messaging service re-posts its notification, and when NexaApp re-sends a start. */
class ForegroundNotificationPosterTest {

    private val posted = mutableListOf<ForegroundNotificationContent>()
    private var allowed = true
    private var platformAccepts = true
    private val poster = ForegroundNotificationPoster(
        canPost = { allowed },
        post = { content -> platformAccepts.also { if (it) posted += content } },
    )

    private fun signedIn(type: AccountType) = SessionState.SignedIn(
        LocalAccount(userId = "u1", username = "amara", displayName = "Amara", type = type, hasPhoto = false),
    )

    private val standard = signedIn(AccountType.STANDARD)
    private val ghost = signedIn(AccountType.GHOST)

    @Test
    fun a_session_change_posts_only_changed_content() {
        poster.onForegroundStarted(ForegroundNotificationContent.Neutral)
        assertFalse(poster.onSession(SessionState.Loading))
        assertTrue(poster.onSession(standard))
        assertFalse(poster.onSession(standard))
        assertTrue(poster.onSession(ghost))
        assertEquals(listOf(ForegroundNotificationContent.Standard, ForegroundNotificationContent.Neutral), posted)
    }

    @Test
    fun signing_out_never_posts_because_the_service_is_being_stopped() {
        poster.onForegroundStarted(ForegroundNotificationContent.Standard)
        assertFalse(poster.onSession(SessionState.SignedOut))
        assertFalse(poster.repost(SessionState.SignedOut))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun nothing_is_posted_once_the_service_is_stopping() {
        poster.onForegroundStarted(ForegroundNotificationContent.Neutral)
        poster.stop()
        assertFalse(poster.onSession(standard))
        assertFalse(poster.repost(standard))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun a_start_command_reposts_unchanged_content_after_a_late_notification_grant() {
        // startForeground posted while POST_NOTIFICATIONS was denied, so nothing showed.
        allowed = false
        poster.onForegroundStarted(ForegroundNotificationContent.Standard)
        assertFalse(poster.repost(standard))

        allowed = true
        assertFalse("a session emission alone changes nothing", poster.onSession(standard))
        assertTrue(poster.repost(standard))
        assertEquals(listOf(ForegroundNotificationContent.Standard), posted)
    }

    @Test
    fun a_refused_post_is_retried_on_the_next_change() {
        poster.onForegroundStarted(ForegroundNotificationContent.Neutral)
        platformAccepts = false
        assertFalse(poster.onSession(standard))
        platformAccepts = true
        assertTrue(poster.onSession(standard))
        assertEquals(listOf(ForegroundNotificationContent.Standard), posted)
    }

    @Test
    fun nexa_app_sends_a_start_when_stopped_or_after_a_notification_grant_only() {
        assertTrue(ForegroundNotificationPoster.startCommandNeeded(false, false, false))
        assertTrue(ForegroundNotificationPoster.startCommandNeeded(false, true, true))
        assertFalse(ForegroundNotificationPoster.startCommandNeeded(true, false, false))
        assertFalse(ForegroundNotificationPoster.startCommandNeeded(true, true, true))
        assertFalse("revoked: nothing to show", ForegroundNotificationPoster.startCommandNeeded(true, true, false))
        assertTrue("granted since the last start", ForegroundNotificationPoster.startCommandNeeded(true, false, true))
    }
}
