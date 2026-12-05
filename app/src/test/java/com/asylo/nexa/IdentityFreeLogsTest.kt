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

    /** One string literal, escapes included. */
    private val literal = """"(?:[^"\\]|\\.)*""""

    /** Every literal matched by [pattern]'s first group, per file under main. */
    private fun everyMatch(pattern: Regex): Map<String, List<String>> =
        mainSources.walk().filter { it.isFile && it.extension == "kt" }.associate { file ->
            file.relativeTo(mainSources).invariantSeparatorsPath to
                pattern.findAll(file.readText()).map { it.groupValues[1] }.toList()
        }

    /**
     * The message of every log call, including calls whose arguments span lines and messages
     * wrapped into several literals joined with `+`.
     */
    private fun everyLogMessage(): Map<String, List<String>> =
        everyMatch(Regex("""\b(?:DataLog|Log)\.[vdiwe]\(\s*(?:\w+|"[^"]*"),\s*($literal(?:\s*\+\s*$literal)*)"""))

    /** The message of every exception the app builds itself; callers log these with the throwable. */
    private fun everyExceptionMessage(): Map<String, List<String>> =
        everyMatch(Regex("""(?:\b\w*(?:Exception|Error)|\berror)\(\s*($literal(?:\s*\+\s*$literal)*)"""))

    /**
     * A device, peer, endpoint, group or account ID, or a name, also as a property
     * (`${bundle.sourceID}`, `${bundle?.sourceID}`).
     */
    private val anIdentity = Regex(
        """\$\{?(?:\w+\??\.)*(peerDeviceId|deviceId|deviceID|remoteDeviceId|sourceDeviceId|recipientId|recipientID|""" +
            """receiverId|receiverID|senderId|senderID|sourceId|sourceID|destinationId|destinationID|peerId|peerID|""" +
            """peerIds|endpointId|groupId|groupID|userId|ownerId|ownerUserId|owner|username|displayName|""" +
            """generatedId|keyName)\b"""
    )

    private fun leaks(messages: Map<String, List<String>>, pattern: Regex): List<String> =
        messages.flatMap { (file, list) -> list.filter { pattern.containsMatchIn(it) }.map { "$file: $it" } }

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
        assertTrue(messages.getValue("data/network/dtn/DTNMessageManager.kt").any { it.startsWith("\"Destination ") })
        assertEquals(emptyList<String>(), leaks(messages, anIdentity))
    }

    @Test
    fun noExceptionTheAppThrowsNamesAnId() {
        val messages = everyExceptionMessage()
        // Sanity: the scan sees the app's own exceptions (DTN bundle parsing, payload sends, crypto sizes).
        assertTrue(messages.getValue("data/network/dtn/DTNMessageManager.kt").any { it.contains("Failed to send payload") })
        assertEquals(emptyList<String>(), leaks(messages, anIdentity))
    }

    @Test
    fun noLogMessageRepeatsAnExceptionMessage() {
        // An exception's text can carry whatever its thrower put there; log its class instead.
        val exceptionText = Regex("""\$\{?\w+\??\.(message|localizedMessage)\b""")
        assertEquals(emptyList<String>(), leaks(everyLogMessage(), exceptionText))
    }
}
