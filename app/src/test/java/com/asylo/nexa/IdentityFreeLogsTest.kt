package com.asylo.nexa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Logcat output can't be captured in JVM tests (DataLog is a no-op there and NexaApp needs
 * libsodium), so this guards the source of NexaApp and MessagingEngine instead: no log message may
 * carry this device's ID, a peer's device ID, an account or a message. NearbyServiceLoggingTest
 * does the same for NearbyService.
 */
class IdentityFreeLogsTest {

    private fun source(relative: String): String {
        val path = "src/main/java/com/asylo/nexa/$relative"
        // Gradle runs unit tests from the module directory; an IDE may run them from the root.
        return listOf(File(path), File("app/$path")).first { it.isFile }.readText()
    }

    private fun logMessages(relative: String): List<String> =
        Regex("""(?:DataLog|Log)\.[vdiwe]\(TAG, "([^"]*)"""").findAll(source(relative)).map { it.groupValues[1] }.toList()

    private val identifying =
        Regex("""\$\{?(peerDeviceId|deviceId|deviceID|generatedId|bundleId|owner|userId|text|bytes|message)\b""")

    @Test
    fun nexaAppLogsNoDeviceId() {
        val messages = logMessages("NexaApp.kt")
        assertTrue(messages.isNotEmpty())
        assertEquals(emptyList<String>(), messages.filter { identifying.containsMatchIn(it) })
    }

    @Test
    fun messagingEngineLogsNoPeerOrMessage() {
        val messages = logMessages("data/messaging/MessagingEngine.kt")
        assertTrue(messages.isNotEmpty())
        assertEquals(emptyList<String>(), messages.filter { identifying.containsMatchIn(it) })
    }
}
