package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.MeshPhase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Records every host call; it has no shutdown/stop-DTN method by design. */
class FakeMeshHost(
    var signedIn: Boolean = true,
    var permissions: Boolean = true,
) : MeshHost {
    val calls = mutableListOf<String>()

    override fun isSignedIn() = signedIn
    override fun hasMeshPermissions() = permissions
    override fun ensureCoreInitialized() {
        calls += "core"
    }
    override fun startRadios(advertise: Boolean, discover: Boolean) {
        calls += "start(adv=$advertise,disc=$discover)"
    }
    override fun stopAdvertising() {
        calls += "stopAdvertising"
    }
    override fun stopDiscovery() {
        calls += "stopDiscovery"
    }
    override fun disconnectAll() {
        calls += "disconnectAll"
    }
    override fun disconnectDevice(deviceId: String) {
        calls += "disconnect:$deviceId"
    }
    override fun ensureMessagingService() {
        calls += "service"
    }
    override fun stopMessagingService() {
        calls += "stopMessagingService"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NexaMeshControllerTest {

    private val host = FakeMeshHost()

    private fun TestScope.controller() =
        NexaMeshController(host, backgroundScope, UnconfinedTestDispatcher(testScheduler))

    @Test
    fun ensureStarted_signedInWithPermissions_runs() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(listOf("core", "start(adv=true,disc=true)", "service"), host.calls)
        assertEquals(MeshPhase.Running, mesh.status.value.phase)
    }

    @Test
    fun ensureStarted_signedOut_doesNothing() = runTest(UnconfinedTestDispatcher()) {
        host.signedIn = false
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertTrue(host.calls.isEmpty())
        assertEquals(MeshPhase.Idle, mesh.status.value.phase)
    }

    @Test
    fun ensureStarted_withoutPermissions_fails() = runTest(UnconfinedTestDispatcher()) {
        host.permissions = false
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertTrue(host.calls.isEmpty())
        assertTrue(mesh.status.value.phase is MeshPhase.Failed)
    }

    @Test
    fun ensureStarted_respectsPauseFlags() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.setAdvertisingPaused(true)
        advanceUntilIdle()
        host.calls.clear()

        mesh.ensureStarted()
        advanceUntilIdle()

        assertEquals(listOf("core", "start(adv=false,disc=true)", "service"), host.calls)
    }

    @Test
    fun restartAll_stopsWaitsAndStarts() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.restartAll()
        assertEquals(
            listOf("stopAdvertising", "stopDiscovery", "core", "start(adv=true,disc=true)", "service"),
            host.calls,
        )
        assertTrue(testScheduler.currentTime >= 250)
    }

    @Test
    fun stopForSignOut_stopsRadiosAndServiceOnly() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.stopForSignOut()
        assertEquals(listOf("stopAdvertising", "stopDiscovery", "disconnectAll", "stopMessagingService"), host.calls)
        assertEquals(MeshPhase.Stopped, mesh.status.value.phase)
    }
}
