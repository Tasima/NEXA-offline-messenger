package com.asylo.nexa.shell

import com.asylo.nexa.core.designsystem.component.statusbar.ConnectivityOverride
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.NetworkingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The restarts the person asks for (Restart radios, Nearby "Try again", pull to refresh): they
 * outlive the screen that asked, and a discovery refresh never flashes "Mesh off".
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NexaMeshControllerRestartTest {

    private val host = FakeMeshHost()

    private fun TestScope.controller() =
        NexaMeshController(host, backgroundScope, UnconfinedTestDispatcher(testScheduler))

    private fun TestScope.phasesOf(mesh: NexaMeshController): List<MeshPhase> {
        val seen = mutableListOf<MeshPhase>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { mesh.status.collect { seen += it.phase } }
        return seen
    }

    private fun phase(mesh: NexaMeshController) = mesh.status.value.phase

    /** What the status bar shows right now (permissions granted). */
    private fun statusBar(mesh: NexaMeshController): ConnectivityOverride? =
        StatusBarMapper.overrideOf(host.connectivity.value, mesh.status.value, nearbyPermissionsGranted = true)

    /** Running on discovery alone: advertising paused, no connection. */
    private fun TestScope.runningOnDiscoveryOnly(): NexaMeshController {
        val mesh = controller()
        mesh.setAdvertisingPaused(true)
        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(MeshPhase.Running, phase(mesh))
        host.calls.clear()
        host.confirmStarts = false
        return mesh
    }

    @Test
    fun restartAll_cancelledByItsScreen_stillStartsTheRadios() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        host.calls.clear()
        host.confirmStarts = false

        // The person confirms Restart radios and leaves the screen during the pause.
        val screen = launch { mesh.restartAll() }
        runCurrent()
        screen.cancel()
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)

        assertEquals(
            listOf("stopAdvertising", "stopDiscovery", "core", "start(adv=true,disc=true)", "service"),
            host.calls,
        )
        assertEquals(MeshPhase.Starting, phase(mesh))
        host.connectivity.update { it.copy(isAdvertising = true) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun restartAll_cancelledByItsScreen_neverSticksInStarting() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        host.confirmStarts = false

        val screen = launch { mesh.restartAll() }
        runCurrent()
        screen.cancel()
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + NexaMeshController.START_TIMEOUT_MS + 1)

        // Nearby never answered: an honest timeout, not Starting for good.
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_START_TIMEOUT), phase(mesh))
    }

    @Test
    fun aStartCancelledWithItsScopeIsNotReportedAsAFailure() = runTest(UnconfinedTestDispatcher()) {
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        // The main hop waits for the scheduler, so the start is cancelled inside it.
        val mesh = NexaMeshController(host, scope, StandardTestDispatcher(testScheduler))
        mesh.ensureStarted()
        assertEquals(MeshPhase.Starting, phase(mesh))

        scope.cancel()
        advanceUntilIdle()

        assertFalse(phase(mesh) is MeshPhase.Failed)
        assertFalse(host.calls.any { it.startsWith("start(") })
    }

    @Test
    fun restartDiscovery_onDiscoveryAlone_isStartingUntilDiscoveryReturns() = runTest(UnconfinedTestDispatcher()) {
        val mesh = runningOnDiscoveryOnly()
        val phases = phasesOf(mesh)
        val atStop = mutableListOf<MeshPhase>()
        host.onStop = { atStop += phase(mesh) }

        launch { mesh.restartDiscovery() }
        runCurrent()
        assertEquals(listOf<MeshPhase>(MeshPhase.Starting), atStop)
        assertEquals(ConnectivityOverride.MeshStarting, statusBar(mesh))

        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)
        assertEquals(listOf("stopDiscovery", "start(adv=false,disc=true)"), host.calls)
        // Nearby confirms ~4 s later; until then the bar says starting, not "Mesh off".
        advanceTimeBy(4_000)
        assertEquals(ConnectivityOverride.MeshStarting, statusBar(mesh))

        host.connectivity.update { it.copy(isDiscovering = true) }
        assertEquals(listOf(MeshPhase.Running, MeshPhase.Starting, MeshPhase.Running), phases)
        assertNull(statusBar(mesh))
    }

    @Test
    fun restartDiscovery_onDiscoveryAlone_failsWithNearbysReason() = runTest(UnconfinedTestDispatcher()) {
        val mesh = runningOnDiscoveryOnly()

        launch { mesh.restartDiscovery() }
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)
        host.transportEvents.emit(NetworkingEvent.DiscoveryFailed("disc broke"))

        assertEquals(MeshPhase.Failed("disc broke"), phase(mesh))
        assertEquals(ConnectivityOverride.MeshOff, statusBar(mesh))
    }

    @Test
    fun restartDiscovery_pausedDuringThePause_runsAtOnce() = runTest(UnconfinedTestDispatcher()) {
        val mesh = runningOnDiscoveryOnly()

        launch { mesh.restartDiscovery() }
        runCurrent()
        mesh.setDiscoveryPaused(true)
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)

        // Nothing left to wait for: not stuck in Starting, and discovery stays off.
        assertEquals(MeshPhase.Running, phase(mesh))
        assertFalse(host.calls.any { it.startsWith("start(") })
    }

    @Test
    fun restartDiscovery_cancelledByItsScreen_stillRestartsDiscovery() = runTest(UnconfinedTestDispatcher()) {
        val mesh = runningOnDiscoveryOnly()

        val screen = launch { mesh.restartDiscovery() }
        runCurrent()
        screen.cancel()
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)

        assertEquals(listOf("stopDiscovery", "start(adv=false,disc=true)"), host.calls)
        host.connectivity.update { it.copy(isDiscovering = true) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun restartDiscovery_whileAdvertising_staysRunning() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        host.calls.clear()
        val phases = phasesOf(mesh)

        mesh.restartDiscovery()

        assertEquals(listOf<MeshPhase>(MeshPhase.Running), phases)
        assertEquals(listOf("stopDiscovery", "start(adv=false,disc=true)"), host.calls)
        assertNull(statusBar(mesh))
    }

    @Test
    fun startVerdictWaitsOnlyForTheRequestedRadios() {
        val idle = ConnectivityState()
        val discoveryOnly = setOf(MeshRadio.Discovery)
        assertNull(NexaMeshController.startVerdict(idle, MeshStatus(), emptyMap(), discoveryOnly))
        // Advertising wasn't restarted, so its old failure doesn't settle a discovery refresh...
        assertNull(
            NexaMeshController.startVerdict(idle, MeshStatus(), mapOf(MeshRadio.Advertising to "a"), discoveryOnly),
        )
        // ...but a discovery failure does.
        assertEquals(
            MeshPhase.Failed("d"),
            NexaMeshController.startVerdict(idle, MeshStatus(), mapOf(MeshRadio.Discovery to "d"), discoveryOnly),
        )
        assertEquals(
            MeshPhase.Running,
            NexaMeshController.startVerdict(idle, MeshStatus(discoveryPaused = true), emptyMap(), discoveryOnly),
        )
    }
}
