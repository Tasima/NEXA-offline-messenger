package com.asylo.nexa.service

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Robolectric (plain Application: no libsodium): the foreground notification as Android sees it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
class ForegroundNotificationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    @Test
    fun standard_shows_running_and_relaying_privately() {
        val notification = ForegroundNotification.build(context, ForegroundNotificationContent.Standard)
        assertEquals("NEXA is running", notification.title())
        assertEquals("Relaying messages nearby", notification.text())
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(ForegroundNotification.CHANNEL_ID, notification.channelId)
        assertEquals(R.drawable.ic_chat, notification.smallIcon.resId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun ghost_shows_the_neutral_title_alone_and_nothing_on_a_secure_lock_screen() {
        val notification = ForegroundNotification.build(context, ForegroundNotificationContent.Neutral)
        assertEquals("NEXA is running", notification.title())
        assertNull(notification.text())
        assertEquals(Notification.VISIBILITY_SECRET, notification.visibility)
        assertNull(notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertNull(notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        assertNull(notification.publicVersion)
    }

    @Test
    fun tap_opens_conversations_in_main_activity_through_an_immutable_intent() {
        val pending = ForegroundNotification.build(context, ForegroundNotificationContent.Standard).contentIntent
        val shadow = shadowOf(pending)
        assertTrue(shadow.isActivityIntent)
        assertTrue(shadow.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertTrue(shadow.flags and PendingIntent.FLAG_UPDATE_CURRENT != 0)
        val intent = shadow.savedIntent
        assertEquals(context.packageName, intent.component?.packageName)
        assertEquals("com.asylo.nexa.MainActivity", intent.component?.className)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertEquals(NotificationRoute.ROUTE_CONVERSATIONS, intent.getStringExtra(NotificationRoute.EXTRA_ROUTE))
        assertEquals(NotificationTarget.Conversations, NotificationRoute.parse(intent))
    }

    @Test
    fun small_icon_is_drawn_white() {
        val relative = "src/main/res/drawable/ic_chat.xml"
        val xml = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        assertTrue(xml.contains("android:fillColor=\"@android:color/white\""))
        assertFalse(xml.contains("black"))
    }
}
