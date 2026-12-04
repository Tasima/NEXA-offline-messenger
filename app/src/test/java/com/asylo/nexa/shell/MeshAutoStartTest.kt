package com.asylo.nexa.shell

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric: MeshAutoStart starts the mesh once Nearby is granted, and again after a notification
 * grant, so a running messaging service is sent the start that re-posts its notification.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MeshAutoStartTest {

    @get:Rule
    val rule = createComposeRule()

    private val mesh = FakeMeshController()
    private val nearby = mutableStateOf(false)
    private val notifications = mutableStateOf(false)

    private fun setEffect() {
        rule.setContent { MeshAutoStart(nearby.value, notifications.value, mesh) }
        rule.waitForIdle()
    }

    @Test
    fun a_notification_grant_runs_the_start_path_again() {
        nearby.value = true
        setEffect()
        assertEquals(1, mesh.ensureStartedCalls)

        rule.runOnIdle { notifications.value = true }
        rule.waitForIdle()
        assertEquals(2, mesh.ensureStartedCalls)
    }

    @Test
    fun without_nearby_nothing_starts_whatever_notifications_do() {
        setEffect()
        rule.runOnIdle { notifications.value = true }
        rule.waitForIdle()
        assertEquals(0, mesh.ensureStartedCalls)

        rule.runOnIdle { nearby.value = true }
        rule.waitForIdle()
        assertEquals(1, mesh.ensureStartedCalls)
    }
}
