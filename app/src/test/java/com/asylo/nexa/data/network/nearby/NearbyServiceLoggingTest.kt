package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * NearbyService needs Play services, so it can't run on the JVM; this guards its source instead.
 * Peer identities (device IDs, endpoint names, display names, keys) and payload content must never
 * reach logcat, and no Toast comes back: screens report failures from NetworkingEvent (P6).
 */
class NearbyServiceLoggingTest {

    private val source: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt"
        // Gradle runs unit tests from the module directory; an IDE may run them from the root.
        listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
    }

    private val logCalls: List<String> by lazy {
        Regex("""DataLog\.[dwe]\(TAG, "([^"]*)"""").findAll(source).map { it.groupValues[1] }.toList()
    }

    @Test
    fun logsOnlyThroughDataLog() {
        assertFalse(source.contains("import android.util.Log"))
        assertFalse(Regex("""(?<!Data)Log\.[vdiwe]\(""").containsMatchIn(source))
        assertTrue(logCalls.isNotEmpty())
    }

    @Test
    fun noLogMessageInterpolatesAnIdentityOrContent() {
        val identifying = Regex("""\$\{?(endpointId|endpoint|deviceId|remoteDeviceId|deviceName|info|connectionInfo|payload(?!\.type)\b|text|update|json|publicKey|remoteDisplayName|effectiveDisplayName)""")
        val leaks = logCalls.filter { identifying.containsMatchIn(it) }
        assertEquals(emptyList<String>(), leaks)
    }

    @Test
    fun showsNoToastAndStillReportsFailuresAsEvents() {
        assertFalse(source.contains("Toast"))
        assertFalse(source.contains("showToast"))
        assertFalse(source.contains("Connection request sent to"))
        assertTrue(source.contains("state.emit(NetworkingEvent.DiscoveryFailed("))
        assertTrue(source.contains("state.emit(NetworkingEvent.ConnectionRequestFailed("))
    }

    @Test
    fun aRequestWithdrawnByCancelReportsNoFailure() {
        val cancel = source.substringAfter("override fun cancelConnection(").substringBefore("\n    }")
        assertTrue(cancel.contains("connectionAttempts.withdraw(endpointId)"))
        val check = source.indexOf("if (connectionAttempts.finish(attempt))")
        assertTrue(check >= 0)
        assertTrue(check < source.indexOf("state.emit(NetworkingEvent.ConnectionRequestFailed("))
    }
}
