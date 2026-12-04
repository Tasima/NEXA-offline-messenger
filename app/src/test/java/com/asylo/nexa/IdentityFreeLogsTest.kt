package com.asylo.nexa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Logcat output can't be captured in JVM tests (DataLog is a no-op there and NexaApp needs
 * libsodium), so this guards the source instead. No log message in the app may carry this
 * device's ID, a peer's device or endpoint ID, or a group ID; NexaApp and MessagingEngine also log
 * no account, bundle ID or message. NearbyServiceLoggingTest does the same for NearbyService.
 */
class IdentityFreeLogsTest {

    private val mainSources: File by lazy {
        val path = "src/main/java/com/asylo/nexa"
        // Gradle runs unit tests from the module directory; an IDE may run them from the root.
        listOf(File(path), File("app/$path")).first { it.isDirectory }
    }

    private fun source(relative: String): String = File(mainSources, relative).readText()

    private fun logMessages(relative: String): List<String> =
        Regex("""(?:DataLog|Log)\.[vdiwe]\(TAG, "([^"]*)"""").findAll(source(relative)).map { it.groupValues[1] }.toList()

    private val identifying =
        Regex("""\$\{?(peerDeviceId|deviceId|deviceID|generatedId|bundleId|owner|userId|text|bytes|message)\b""")

    /** The message literal of every log call, including calls whose arguments span lines. */
    private fun everyLogMessage(): Map<String, List<String>> {
        val call = Regex("""\b(?:DataLog|Log)\.[vdiwe]\(\s*(?:\w+|"[^"]*"),\s*"((?:[^"\\]|\\.)*)"""")
        return mainSources.walk().filter { it.isFile && it.extension == "kt" }.associate { file ->
            file.relativeTo(mainSources).invariantSeparatorsPath to
                call.findAll(file.readText()).map { it.groupValues[1] }.toList()
        }
    }

    /** A device, peer, endpoint or group ID, also as a property (`${bundle.sourceID}`). */
    private val anIdentity = Regex(
        """\$\{?(?:\w+\.)*(peerDeviceId|deviceId|deviceID|remoteDeviceId|sourceDeviceId|recipientId|receiverID|""" +
            """senderID|sourceID|destinationID|peerId|peerID|endpointId|groupId|groupID|userId|generatedId|keyName)\b"""
    )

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

    @Test
    fun noLogMessageInTheAppCarriesADevicePeerOrGroupId() {
        val messages = everyLogMessage()
        // The send, receive, relay and handshake paths are all scanned, multi-line calls included.
        for (file in listOf("data/network/dtn/DTNMessageManager.kt", "data/crypto/KeyManager.kt", "data/messaging/EnhancedMsgHandler.kt")) {
            assertTrue(file, messages[file].orEmpty().size >= 5)
        }
        assertTrue(messages.getValue("data/network/dtn/DTNMessageManager.kt").any { it.startsWith("Destination ") })
        val leaks = messages.flatMap { (file, list) -> list.filter { anIdentity.containsMatchIn(it) }.map { "$file: $it" } }
        assertEquals(emptyList<String>(), leaks)
    }
}
