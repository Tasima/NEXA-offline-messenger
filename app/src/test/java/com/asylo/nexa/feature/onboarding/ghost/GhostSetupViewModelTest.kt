package com.asylo.nexa.feature.onboarding.ghost

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.onboarding.KeyedIdentity
import com.asylo.nexa.feature.onboarding.ScriptedSession
import com.asylo.nexa.feature.onboarding.ghostAccount
import com.asylo.nexa.shell.account
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GhostSetupViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val log = mutableListOf<String>()
    private val session = ScriptedSession(log = log)
    private val key = ByteArray(32) { it.toByte() }
    private val expectedFingerprint = FingerprintUi(KeyFingerprint.of(key).hex)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: GhostSetupViewModel, val events: MutableList<GhostSetupEvent>)

    private fun TestScope.harness(): Harness {
        val vm = GhostSetupViewModel(session, KeyedIdentity(key), ioDispatcher = dispatcher)
        val events = mutableListOf<GhostSetupEvent>()
        val collector = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(collector) { vm.state.collect {} }
        backgroundScope.launch(collector) { vm.events.toList(events) }
        runCurrent()
        return Harness(vm, events)
    }

    private fun GhostSetupViewModel.act(action: GhostSetupAction) = onAction(action) { log += "hold" }

    @Test
    fun intro_offers_resume_when_a_vault_exists() = runTest(dispatcher) {
        session.ghostStatusAnswer = GhostStatus.Resumable("A1B2 C3D4 E5F6 0718")
        val h = harness()
        assertEquals(
            GhostSetupUiState.Intro(resumable = ResumableGhostUi("A1B2 C3D4 E5F6 0718")),
            h.vm.state.value,
        )
    }

    @Test
    fun create_needs_the_acknowledgement() = runTest(dispatcher) {
        val h = harness()
        h.vm.act(GhostSetupAction.Create)
        runCurrent()
        assertTrue(log.isEmpty())
        assertTrue(h.vm.state.value is GhostSetupUiState.Intro)
    }

    @Test
    fun create_holds_onboarding_first_and_shows_creating_for_at_least_600ms() = runTest(dispatcher) {
        val h = harness()
        h.vm.act(GhostSetupAction.Acknowledge(true))
        h.vm.act(GhostSetupAction.Create)
        runCurrent()
        assertEquals(listOf("hold", "continueAsGhost(true)"), log)
        assertEquals(GhostSetupUiState.Creating, h.vm.state.value)

        advanceTimeBy(GhostSetupViewModel.MIN_CREATING_MS - 1)
        runCurrent()
        assertEquals(GhostSetupUiState.Creating, h.vm.state.value)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(GhostSetupUiState.Ready(expectedFingerprint, ghostAccount().username), h.vm.state.value)
        assertTrue(h.events.isEmpty())
    }

    @Test
    fun a_second_create_while_in_flight_is_ignored() = runTest(dispatcher) {
        session.ghostGate = CompletableDeferred()
        val h = harness()
        h.vm.act(GhostSetupAction.Acknowledge(true))
        h.vm.act(GhostSetupAction.Create)
        h.vm.act(GhostSetupAction.Create)
        h.vm.act(GhostSetupAction.TryAgain)
        runCurrent()
        assertEquals(listOf(true), session.ghostCalls)
        assertEquals(1, log.count { it == "hold" })
        session.ghostGate?.complete(Unit)
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(h.vm.state.value is GhostSetupUiState.Ready)
    }

    @Test
    fun failure_releases_the_hold_and_try_again_repeats_the_same_flight() = runTest(dispatcher) {
        session.ghostAnswers += GhostResult.Failed
        val h = harness()
        h.vm.act(GhostSetupAction.Acknowledge(true))
        h.vm.act(GhostSetupAction.Create)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(GhostSetupUiState.Error(GhostSetupError.RegistrationFailed), h.vm.state.value)
        assertEquals(listOf<GhostSetupEvent>(GhostSetupEvent.ReleaseHold), h.events)

        h.vm.act(GhostSetupAction.TryAgain)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(true, true), session.ghostCalls)
        assertEquals(2, log.count { it == "hold" })
        assertTrue(h.vm.state.value is GhostSetupUiState.Ready)
    }

    @Test
    fun missing_secure_storage_is_its_own_error() = runTest(dispatcher) {
        session.ghostAnswers += GhostResult.SecureStorageUnavailable
        val h = harness()
        h.vm.act(GhostSetupAction.Acknowledge(true))
        h.vm.act(GhostSetupAction.Create)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(GhostSetupUiState.Error(GhostSetupError.SecureStorageUnavailable), h.vm.state.value)
    }

    @Test
    fun an_orphaned_vault_returns_to_intro_without_resume_and_says_so() = runTest(dispatcher) {
        session.ghostStatusAnswer = GhostStatus.Resumable("A1B2 C3D4 E5F6 0718")
        session.ghostAnswers += GhostResult.Orphaned
        val h = harness()
        h.vm.act(GhostSetupAction.Resume)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(false), session.ghostCalls)
        assertEquals(GhostSetupUiState.Intro(resumable = null), h.vm.state.value)
        assertEquals(
            listOf(
                GhostSetupEvent.ShowMessage(UiText.Res(R.string.ghost_setup_orphaned)),
                GhostSetupEvent.ReleaseHold,
            ),
            h.events,
        )
    }

    @Test
    fun start_new_asks_first_then_creates_a_new_identity() = runTest(dispatcher) {
        session.ghostStatusAnswer = GhostStatus.Resumable(null)
        val h = harness()
        h.vm.act(GhostSetupAction.StartNew)
        runCurrent()
        assertEquals(false, (h.vm.state.value as GhostSetupUiState.Intro).confirmStartNew) // needs the acknowledgement

        h.vm.act(GhostSetupAction.Acknowledge(true))
        h.vm.act(GhostSetupAction.StartNew)
        runCurrent()
        assertEquals(true, (h.vm.state.value as GhostSetupUiState.Intro).confirmStartNew)
        assertTrue(session.ghostCalls.isEmpty())

        h.vm.act(GhostSetupAction.ConfirmStartNew)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(true), session.ghostCalls)
        assertTrue(h.vm.state.value is GhostSetupUiState.Ready)
    }

    @Test
    fun after_process_death_a_ghost_session_resumes_at_ready() = runTest(dispatcher) {
        session.session.value = SessionState.SignedIn(ghostAccount("ghost-aaaaaaaaaa"))
        val h = harness()
        assertEquals(GhostSetupUiState.Ready(expectedFingerprint, "ghost-aaaaaaaaaa"), h.vm.state.value)
        assertTrue(session.ghostCalls.isEmpty())
    }

    @Test
    fun a_standard_session_releases_the_hold() = runTest(dispatcher) {
        session.session.value = SessionState.SignedIn(account())
        val h = harness()
        assertEquals(listOf<GhostSetupEvent>(GhostSetupEvent.ReleaseHold), h.events)
    }
}
