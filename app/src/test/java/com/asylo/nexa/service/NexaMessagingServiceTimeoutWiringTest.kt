package com.asylo.nexa.service

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The service builds the real messaging engine (libsodium), so it can't run on the JVM; the
 * controller's side is NexaMeshControllerRelayPauseTest. This guards that the dataSync timeout
 * still stops the service and reports the pause to the mesh controller.
 */
class NexaMessagingServiceTimeoutWiringTest {

    private val source: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/service/NexaMessagingService.kt"
        listOf(File(relative), File("app/$relative")).first { it.isFile }.readText().replace("\r\n", "\n")
    }

    @Test
    fun aTimeoutStopsTheServiceAndTellsTheMeshController() {
        val body = source.substringAfter("override fun onTimeout(startId: Int, fgsType: Int)").substringBefore("\n    }")
        val stop = body.indexOf("stopSelf()")
        assertTrue("onTimeout must stop the service", stop >= 0)
        // Reported after the stop, so a failure to reach the controller can't keep the service alive.
        assertTrue(body.indexOf("AppModule.nexaMeshController.onRelayServiceTimedOut()") > stop)
    }
}
