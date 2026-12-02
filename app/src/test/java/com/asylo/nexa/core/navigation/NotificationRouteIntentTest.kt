package com.asylo.nexa.core.navigation

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Intent-level parsing (needs a real [Intent]): a Recents relaunch must never replay a link. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationRouteIntentTest {

    private val peer = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"

    private fun chatIntent() = Intent()
        .putExtra(NotificationRoute.EXTRA_ROUTE, "chat")
        .putExtra(NotificationRoute.EXTRA_PEER_ID, peer)

    @Test
    fun fresh_notification_intent_opens_the_chat() {
        assertEquals(NotificationTarget.Chat(peer), NotificationRoute.parse(chatIntent()))
    }

    @Test
    fun relaunch_from_recents_is_ignored() {
        val fromHistory = chatIntent().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(NotificationRoute.parse(fromHistory))
    }
}
