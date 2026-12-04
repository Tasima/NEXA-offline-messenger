package com.asylo.nexa.service

import androidx.core.app.NotificationCompat
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * JVM: what the foreground notification says for each session (docs/ARCHITECTURE.md,
 * "Foreground service").
 */
class ForegroundNotificationContentTest {

    private fun signedIn(type: AccountType) = SessionState.SignedIn(
        LocalAccount(userId = "u1", username = "amara", displayName = "Amara", type = type, hasPhoto = false),
    )

    @Test
    fun standard_account_says_running_and_relaying_and_stays_private_on_the_lock_screen() {
        val content = ForegroundNotificationContent.forSession(signedIn(AccountType.STANDARD))
        assertEquals(R.string.notification_foreground_title, content.titleRes)
        assertEquals(R.string.notification_foreground_text, content.textRes)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, content.visibility)
    }

    @Test
    fun ghost_gets_the_neutral_title_only_and_is_secret_on_the_lock_screen() {
        val content = ForegroundNotificationContent.forSession(signedIn(AccountType.GHOST))
        assertEquals(R.string.notification_foreground_title, content.titleRes)
        assertNull(content.textRes)
        assertEquals(NotificationCompat.VISIBILITY_SECRET, content.visibility)
    }

    @Test
    fun before_restore_and_after_sign_out_the_notification_is_neutral() {
        assertEquals(ForegroundNotificationContent.Neutral, ForegroundNotificationContent.forSession(SessionState.Loading))
        assertEquals(ForegroundNotificationContent.Neutral, ForegroundNotificationContent.forSession(SessionState.SignedOut))
    }

    @Test
    fun switching_accounts_changes_the_content_so_the_service_reposts() {
        val standard = ForegroundNotificationContent.forSession(signedIn(AccountType.STANDARD))
        val ghost = ForegroundNotificationContent.forSession(signedIn(AccountType.GHOST))
        assertNotEquals(standard, ghost)
        assertEquals(ghost, ForegroundNotificationContent.forSession(SessionState.SignedOut))
        // Same account type, different account: nothing to repost.
        val other = SessionState.SignedIn(
            LocalAccount(userId = "u2", username = "ben", displayName = "Ben", type = AccountType.STANDARD, hasPhoto = true),
        )
        assertEquals(standard, ForegroundNotificationContent.forSession(other))
    }
}
