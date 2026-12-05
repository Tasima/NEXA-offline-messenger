package com.asylo.nexa.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The service builds the real messaging engine (libsodium), so it can't run on the JVM; the
 * controller's side is NexaMeshControllerTest. This guards that a start command (a sticky restart
 * included) without the Nearby permissions stops the service instead of keeping a dataSync
 * foreground service alive that relays nothing.
 */
class NexaMessagingServiceStartWiringTest {

    private val onStartCommand: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/service/NexaMessagingService.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText().replace("\r\n", "\n")
        source.substringAfter("override fun onStartCommand(").substringBefore("\n    }")
    }

    @Test
    fun aStartWithoutNearbyPermissionsStopsTheService() {
        val check = onStartCommand.indexOf("if (!PermissionUtils.hasAllPermissions(this, PermissionUtils.getNearbyPermissions())) {")
        assertTrue("onStartCommand must stop when the Nearby permissions are missing", check >= 0)
        val branch = onStartCommand.substring(check).substringBefore("\n        }")
        assertTrue(branch.contains("if (stopSelfResult(startId)) poster.stop()"))
        assertTrue(branch.contains("return START_NOT_STICKY"))
    }

    @Test
    fun thePermissionCheckComesBeforeAnythingThatKeepsTheServiceRunning() {
        val check = onStartCommand.indexOf("PermissionUtils.getNearbyPermissions()")
        assertEquals("one permission decision", 1, Regex("getNearbyPermissions\\(\\)").findAll(onStartCommand).count())
        assertTrue(check < onStartCommand.indexOf("poster.repost("))
        assertTrue(check < onStartCommand.indexOf("AppModule.meshController.ensureStarted()"))
        assertTrue(check < onStartCommand.indexOf("return START_STICKY"))
    }
}
