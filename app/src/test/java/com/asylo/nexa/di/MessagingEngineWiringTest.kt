package com.asylo.nexa.di

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AppModule needs NexaApp (an Android context and libsodium), so it can't be built on the JVM; this
 * guards the one wiring line instead. MessagingEngine reads the peer row on every send, possibly
 * during sign-out, so the read goes through findPeerProfile (requireOwner), which never caches the
 * owner it is given as the active owner and so can't make a signed-out account active again.
 * (getPeerProfile cached it too, blueprint 6.4, until normalizeOwnerId stopped caching.)
 */
class MessagingEngineWiringTest {

    private val source: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/di/AppModule.kt"
        listOf(File(relative), File("app/$relative")).first { it.isFile }.readText().replace("\r\n", "\n")
    }

    private val engineWiring: String by lazy {
        source.substringAfter("MessagingEngine(\n").substringBefore("\n        )")
    }

    @Test
    fun peerRecordReadsTheRowWithoutCachingTheOwner() {
        val peerRecord = engineWiring.lines().filter { it.trim().startsWith("peerRecord =") }
        assertEquals(listOf("peerRecord = databaseRepository::findPeerProfile,"), peerRecord.map(String::trim))
        assertFalse(engineWiring.contains("getPeerProfile"))
    }

    @Test
    fun theWiringBlockIsTheEngineConstruction() {
        assertTrue(engineWiring.contains("peerDeviceKey = "))
        assertTrue(engineWiring.contains("securityMode = "))
    }
}
