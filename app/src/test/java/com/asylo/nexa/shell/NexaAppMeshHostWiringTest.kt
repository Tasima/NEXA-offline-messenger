package com.asylo.nexa.shell

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * NexaAppMeshHost needs the real NexaApp (libsodium), so it can't run on the JVM; the controller's
 * side is tested with FakeMeshHost (NexaMeshControllerTest.aCoreThatCannotStartFailsAtOnce). This
 * guards that the production host turns a swallowed core set-up error into a failed start.
 */
class NexaAppMeshHostWiringTest {

    private val source: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/shell/NexaAppMeshHost.kt"
        listOf(File(relative), File("app/$relative")).first { it.isFile }.readText().replace("\r\n", "\n")
    }

    @Test
    fun aCoreThatDidNotInitialiseFailsTheStartAtOnce() {
        val body = source.substringAfter("override fun ensureCoreInitialized()").substringBefore("\n    }")
        val init = body.indexOf("app.ensureCoreInitialized()")
        assertTrue(init >= 0)
        assertTrue(body.indexOf("check(app.isSystemReady())") > init)
    }
}
