package com.asylo.nexa.shell

import com.asylo.nexa.core.designsystem.component.statusbar.ConnectivityOverride
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.isRelayPaused
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android 15+ stops the foreground service at the dataSync time limit (onTimeout). The controller
 * then stops the radios and says the relay is paused, until a restart brings it all back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NexaMeshControllerRelayPauseTest {

    private val host = FakeMeshHost()
    private val paused = MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED)

    private fun TestScope.controller() =
        NexaMeshController(host, backgroundScope, UnconfinedTestDispatcher(testScheduler))

    private fun TestScope.running(): NexaMeshController {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(MeshPhase.Running, mesh.status.value.phase)
        host.calls.clear()
        return mesh
    }

    private fun statusBar(mesh: NexaMeshController): ConnectivityOverride? =
        StatusBarMapper.overrideOf(host.connectivity.value, mesh.status.value, nearbyPermissionsGranted = true)

    @Test
    fun aServiceTimeoutStopsTheRelayAndSaysWhy() = runTest(UnconfinedTestDispatcher()) {
        val mesh = running()

        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()

        assertEquals(listOf("stopAdvertising", "stopDiscovery", "disconnectAll", "stopMessagingService"), host.calls)
        assertEquals(paused, mesh.status.value.phase)
        assertTrue(mesh.status.value.phase.isRelayPaused)
        assertEquals(ConnectivityOverride.RelayPaused, statusBar(mesh))
    }

    @Test
    fun restartAfterAPauseStartsTheRadiosAndTheServiceAgain() = runTest(UnconfinedTestDispatcher()) {
        val mesh = running()
        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()
        assertEquals(paused, mesh.status.value.phase)
        host.calls.clear()

        mesh.restartAll()

        assertEquals(
            listOf("stopAdvertising", "stopDiscovery", "core", "start(adv=true,disc=true)", "service"),
            host.calls,
        )
        assertEquals(MeshPhase.Running, mesh.status.value.phase)
        assertEquals(null, statusBar(mesh))
    }

    @Test
    fun aStartStillWaitingForTheRadiosDoesNotHideThePause() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        assertEquals(MeshPhase.Starting, mesh.status.value.phase)

        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()
        // A late confirmation of the retired start no longer settles the phase.
        host.connectivity.update { it.copy(isDiscovering = true) }

        assertEquals(paused, mesh.status.value.phase)
    }

    @Test
    fun resumingAPausedRadioWaitsForTheRestart() = runTest(UnconfinedTestDispatcher()) {
        val mesh = running()
        mesh.setAdvertisingPaused(true)
        advanceUntilIdle()
        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()
        host.calls.clear()

        mesh.setAdvertisingPaused(false)
        advanceUntilIdle()

        assertTrue(host.calls.isEmpty())
        assertEquals(paused, mesh.status.value.phase)
    }

    @Test
    fun onlyTheRelayOfSomeoneSignedInIsReportedPaused() = runTest(UnconfinedTestDispatcher()) {
        val mesh = running()
        mesh.stopForSignOut()
        host.signedIn = false
        host.calls.clear()

        // Sign-out already stopped everything: a late timeout leaves it Stopped.
        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()
        assertTrue(host.calls.isEmpty())
        assertEquals(MeshPhase.Stopped, mesh.status.value.phase)

        host.signedIn = true
        mesh.ensureStarted()
        advanceUntilIdle()
        mesh.onRelayServiceTimedOut()
        advanceUntilIdle()
        assertEquals(paused, mesh.status.value.phase)
    }
}
