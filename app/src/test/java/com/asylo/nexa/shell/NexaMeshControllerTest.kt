package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.NetworkingEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Records every host call; it has no shutdown/stop-DTN method by design. Like Nearby, a start only
 * shows in [connectivity] later: at once when [confirmStarts] is on, else when a test says so.
 */
class FakeMeshHost(
    var signedIn: Boolean = true,
    var permissions: Boolean = true,
    var confirmStarts: Boolean = true,
    var coreFails: Boolean = false,
) : MeshHost {
    val calls = mutableListOf<String>()
    override val connectivity = MutableStateFlow(ConnectivityState())
    override val transportEvents = MutableSharedFlow<NetworkingEvent>(extraBufferCapacity = 8)

    /** Runs on every stop call (to look at the controller at that moment). */
    var onStop: () -> Unit = {}

    override fun isSignedIn() = signedIn
    override fun hasMeshPermissions() = permissions
    override fun ensureCoreInitialized() {
        calls += "core"
        check(!coreFails) { MeshPhase.REASON_CORE_FAILED }
    }
    override fun startRadios(advertise: Boolean, discover: Boolean) {
        calls += "start(adv=$advertise,disc=$discover)"
        if (confirmStarts) {
            connectivity.update {
                it.copy(isAdvertising = it.isAdvertising || advertise, isDiscovering = it.isDiscovering || discover)
            }
        }
    }
    override fun stopAdvertising() {
        calls += "stopAdvertising"
        onStop()
        connectivity.update { it.copy(isAdvertising = false) }
    }
    override fun stopDiscovery() {
        calls += "stopDiscovery"
        onStop()
        connectivity.update { it.copy(isDiscovering = false) }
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

    /** Every phase the controller publishes, in order. */
    private fun TestScope.phasesOf(mesh: NexaMeshController): List<MeshPhase> {
        val seen = mutableListOf<MeshPhase>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { mesh.status.collect { seen += it.phase } }
        return seen
    }

    private fun phase(mesh: NexaMeshController) = mesh.status.value.phase

    @Test
    fun ensureStarted_signedInWithPermissions_runsOnceTheRadiosConfirm() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(listOf("core", "start(adv=true,disc=true)", "service"), host.calls)
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun ensureStarted_signedOut_doesNothing() = runTest(UnconfinedTestDispatcher()) {
        host.signedIn = false
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertTrue(host.calls.isEmpty())
        assertEquals(MeshPhase.Idle, phase(mesh))
    }

    @Test
    fun ensureStarted_withoutPermissions_failsAndStopsTheService() = runTest(UnconfinedTestDispatcher()) {
        host.permissions = false
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        // A service a sticky restart brought back would relay nothing: no radio can run.
        assertEquals(listOf("stopMessagingService"), host.calls)
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_PERMISSIONS), phase(mesh))
    }

    @Test
    fun restartAll_withoutPermissions_stopsTheServiceAndSaysWhy() = runTest(UnconfinedTestDispatcher()) {
        host.permissions = false
        val mesh = controller()
        mesh.restartAll()
        assertEquals(listOf("stopAdvertising", "stopDiscovery", "stopMessagingService"), host.calls)
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_PERMISSIONS), phase(mesh))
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
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun aCoreThatCannotStartFailsAtOnce() = runTest(UnconfinedTestDispatcher()) {
        host.coreFails = true
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_CORE_FAILED), phase(mesh))
        assertEquals(listOf("core"), host.calls)
    }

    @Test
    fun staysStartingUntilTheTransportShowsAdvertisingOrDiscovery() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        assertEquals(MeshPhase.Starting, phase(mesh))

        // Nearby took ~4 s on the emulator (18 s on a first launch).
        advanceTimeBy(18_000)
        assertEquals(MeshPhase.Starting, phase(mesh))

        host.connectivity.update { it.copy(isAdvertising = true) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun aConnectionAloneAlsoEndsStarting() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        host.connectivity.update { it.copy(connectedEndpointIds = setOf("ep")) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun failsWithNearbysReasonOnceEveryRequestedRadioFailed() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()

        host.transportEvents.emit(NetworkingEvent.AdvertisingFailed("adv broke"))
        assertEquals("discovery may still start", MeshPhase.Starting, phase(mesh))
        host.transportEvents.emit(NetworkingEvent.ConnectionRejected("ep"))
        assertEquals(MeshPhase.Starting, phase(mesh))

        host.transportEvents.emit(NetworkingEvent.DiscoveryFailed("disc broke"))
        assertEquals(MeshPhase.Failed("adv broke"), phase(mesh))
    }

    @Test
    fun aSingleRequestedRadioFailingFailsTheStart() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.setAdvertisingPaused(true)
        mesh.ensureStarted()
        runCurrent()

        host.transportEvents.emit(NetworkingEvent.DiscoveryFailed(null))
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_START_FAILED), phase(mesh))
    }

    @Test
    fun aFailureWhileTheOtherRadioWorksStillRuns() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        host.transportEvents.emit(NetworkingEvent.AdvertisingFailed("adv broke"))
        host.connectivity.update { it.copy(isDiscovering = true) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun failsHonestlyOnTimeoutThenRunsIfTheRadiosComeUpLate() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()

        advanceTimeBy(NexaMeshController.START_TIMEOUT_MS - 1)
        assertEquals(MeshPhase.Starting, phase(mesh))
        advanceTimeBy(2)
        assertEquals(MeshPhase.Failed(MeshPhase.REASON_START_TIMEOUT), phase(mesh))

        host.connectivity.update { it.copy(isDiscovering = true) }
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun restartAll_isStartingBeforeTheRadiosStopAndNeverDipsBelowIt() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(MeshPhase.Running, phase(mesh))
        host.calls.clear()
        host.confirmStarts = false
        val atStop = mutableListOf<MeshPhase>()
        host.onStop = { atStop += phase(mesh) }
        val phases = phasesOf(mesh)

        launch { mesh.restartAll() }
        runCurrent()
        assertEquals(listOf(MeshPhase.Starting, MeshPhase.Starting), atStop)
        advanceTimeBy(NexaMeshController.RESTART_PAUSE_MS + 1)
        assertEquals(MeshPhase.Starting, phase(mesh))
        advanceTimeBy(4_000)
        host.connectivity.update { it.copy(isAdvertising = true, isDiscovering = true) }

        assertEquals(listOf(MeshPhase.Running, MeshPhase.Starting, MeshPhase.Running), phases)
        assertEquals(
            listOf("stopAdvertising", "stopDiscovery", "core", "start(adv=true,disc=true)", "service"),
            host.calls,
        )
    }

    @Test
    fun restartAll_signedOut_leavesNoStartingBehind() = runTest(UnconfinedTestDispatcher()) {
        host.signedIn = false
        val mesh = controller()
        mesh.restartAll()
        assertEquals(listOf("stopAdvertising", "stopDiscovery"), host.calls)
        assertEquals(MeshPhase.Idle, phase(mesh))
    }

    @Test
    fun bothRadiosPausedRunsAtOnce() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.setAdvertisingPaused(true)
        mesh.setDiscoveryPaused(true)
        mesh.ensureStarted()
        runCurrent()
        assertEquals(MeshPhase.Running, phase(mesh))
        assertTrue(host.calls.contains("start(adv=false,disc=false)"))
    }

    @Test
    fun pausingBothWhileStartingRuns() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        mesh.setAdvertisingPaused(true)
        assertEquals(MeshPhase.Starting, phase(mesh))
        mesh.setDiscoveryPaused(true)
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun resumingARadioWhileStartingStartsIt() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.setDiscoveryPaused(true)
        mesh.ensureStarted()
        runCurrent()
        host.calls.clear()

        mesh.setDiscoveryPaused(false)
        runCurrent()
        assertEquals(listOf("start(adv=false,disc=true)"), host.calls)
    }

    @Test
    fun ensureStartedOnAWorkingMeshStaysRunning() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.ensureStarted()
        advanceUntilIdle()
        val phases = phasesOf(mesh)

        mesh.ensureStarted()
        advanceUntilIdle()
        assertEquals(listOf<MeshPhase>(MeshPhase.Running), phases)
    }

    @Test
    fun signOutWhileStartingStaysStopped() = runTest(UnconfinedTestDispatcher()) {
        host.confirmStarts = false
        val mesh = controller()
        mesh.ensureStarted()
        runCurrent()
        mesh.stopForSignOut()
        assertEquals(MeshPhase.Stopped, phase(mesh))

        host.connectivity.update { it.copy(isAdvertising = true) }
        advanceTimeBy(NexaMeshController.START_TIMEOUT_MS + 1)
        assertEquals(MeshPhase.Stopped, phase(mesh))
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
        assertEquals(MeshPhase.Running, phase(mesh))
    }

    @Test
    fun stopForSignOut_stopsRadiosAndServiceOnly() = runTest(UnconfinedTestDispatcher()) {
        val mesh = controller()
        mesh.stopForSignOut()
        assertEquals(listOf("stopAdvertising", "stopDiscovery", "disconnectAll", "stopMessagingService"), host.calls)
        assertEquals(MeshPhase.Stopped, phase(mesh))
    }

    @Test
    fun startVerdictRules() {
        val idle = ConnectivityState()
        val none = emptyMap<MeshRadio, String?>()
        assertNull(NexaMeshController.startVerdict(idle, MeshStatus(), none))
        assertEquals(MeshPhase.Running, NexaMeshController.startVerdict(ConnectivityState(isDiscovering = true), MeshStatus(), none))
        assertEquals(
            MeshPhase.Running,
            NexaMeshController.startVerdict(idle, MeshStatus(advertisingPaused = true, discoveryPaused = true), none),
        )
        // A failure of a paused radio doesn't count.
        assertNull(
            NexaMeshController.startVerdict(
                idle,
                MeshStatus(discoveryPaused = true),
                mapOf(MeshRadio.Discovery to "x"),
            ),
        )
        assertEquals(
            MeshPhase.Failed("a"),
            NexaMeshController.startVerdict(idle, MeshStatus(discoveryPaused = true), mapOf(MeshRadio.Advertising to "a")),
        )
    }
}
