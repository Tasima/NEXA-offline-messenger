package com.asylo.nexa.di

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AppModule needs NexaApp (an Android context and libsodium), so it can't be built on the JVM; this
 * guards the one wiring line instead. MessagingEngine reads the peer row on every send, possibly
 * during sign-out, so the read must not go through getPeerProfile, which caches the owner it is
 * given as the active owner (blueprint 6.4) and could make a signed-out account active again.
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
