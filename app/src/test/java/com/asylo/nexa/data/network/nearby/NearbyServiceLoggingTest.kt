package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * NearbyService needs Play services, so it can't run on the JVM; this guards its source instead.
 * Peer identities (device IDs, endpoint names, display names, keys) and payload content must never
 * reach logcat, and the "Connection request sent" debug toast must not come back.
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
    fun theConnectionRequestSentToastIsGoneButTheFailureToastsStay() {
        assertFalse(source.contains("Connection request sent to"))
        assertTrue(source.contains("showToast(\"Discovery failed:"))
        assertTrue(source.contains("showToast(\"Connection request to "))
    }

    @Test
    fun aRequestWithdrawnByCancelSkipsTheFailureToast() {
        val cancel = source.substringAfter("override fun cancelConnection(").substringBefore("\n    }")
        assertTrue(cancel.contains("connectionAttempts.withdraw(endpointId)"))
        val check = source.indexOf("if (connectionAttempts.finish(attempt))")
        assertTrue(check >= 0)
        assertTrue(check < source.indexOf("showToast(\"Connection request to "))
    }
}
