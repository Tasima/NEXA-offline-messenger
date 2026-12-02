package com.asylo.nexa.feature.safety

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.data.session.FakeUiPrefs
import com.asylo.nexa.feature.peers.FakeMessaging
import com.asylo.nexa.feature.peers.FakeNetworking
import com.asylo.nexa.feature.peers.FakeSession
import com.asylo.nexa.feature.peers.FakeSettingsRepository
import com.asylo.nexa.feature.peers.profile
import com.asylo.nexa.feature.peers.signedIn
import com.asylo.nexa.feature.peers.summary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SafetyViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = FakeSettingsRepository()
    private val networking = FakeNetworking()
    private val messaging = FakeMessaging()
    private val prefs = FakeUiPrefs()
    private val session = FakeSession()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SafetyViewModel {
        val vm = SafetyViewModel(settings, networking, messaging, prefs, session)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private fun trustedPeers() {
        networking.put(
            profile(deviceId = "a", visibility = PeerVisibility.TRUSTED),
            profile(deviceId = "b", visibility = PeerVisibility.TRUSTED),
            profile(deviceId = "c", visibility = PeerVisibility.OPEN),
            profile(deviceId = "d", visibility = PeerVisibility.BLOCKED),
        )
        // Chats with a (trusted), c (open), d (blocked) and an unknown peer e.
        messaging.summaries.value = listOf(summary("a"), summary("c"), summary("d"), summary("e"))
    }

    @Test
    fun counts_trusted_contacts_and_chats_that_would_pause() = runTest(dispatcher) {
        trustedPeers()
        val vm = viewModel()
        assertEquals(2, vm.state.value.trustedCount)
        assertEquals(2, vm.state.value.untrustedChatCount)
        assertEquals(MessagingSecurityMode.OPEN, vm.state.value.securityMode)
    }

    @Test
    fun trusted_only_with_nobody_trusted_warns_first() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED))
        assertEquals(SafetyDialog.NoTrustedContacts, vm.state.value.dialog)
        assertEquals(MessagingSecurityMode.OPEN, settings.messagingSecurityModeFlow.value)

        vm.onAction(SafetyAction.DismissDialog)
        assertNull(vm.state.value.dialog)
        assertEquals(MessagingSecurityMode.OPEN, settings.messagingSecurityModeFlow.value)

        vm.onAction(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED))
        vm.onAction(SafetyAction.ConfirmDialog)
        assertEquals(MessagingSecurityMode.REQUIRE_TRUSTED, settings.messagingSecurityModeFlow.value)
        assertEquals(MessagingSecurityMode.REQUIRE_TRUSTED, vm.state.value.securityMode)
        assertNull(vm.state.value.dialog)
    }

    @Test
    fun trusted_only_with_trusted_contacts_states_the_counts() = runTest(dispatcher) {
        trustedPeers()
        val vm = viewModel()
        vm.onAction(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED))
        assertEquals(SafetyDialog.SomeTrusted(trusted = 2, pausedChats = 2), vm.state.value.dialog)
        vm.onAction(SafetyAction.ConfirmDialog)
        assertEquals(MessagingSecurityMode.REQUIRE_TRUSTED, settings.messagingSecurityModeFlow.value)
    }

    @Test
    fun going_back_to_open_is_confirmed_and_reselecting_does_nothing() = runTest(dispatcher) {
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)
        val vm = viewModel()
        vm.onAction(SafetyAction.SelectMode(MessagingSecurityMode.REQUIRE_TRUSTED))
        assertNull(vm.state.value.dialog)

        vm.onAction(SafetyAction.SelectMode(MessagingSecurityMode.OPEN))
        assertEquals(SafetyDialog.BackToOpen, vm.state.value.dialog)
        vm.onAction(SafetyAction.ConfirmDialog)
        assertEquals(MessagingSecurityMode.OPEN, settings.messagingSecurityModeFlow.value)
    }

    @Test
    fun standard_users_can_toggle_screen_security() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.state.value.screenSecurity)
        assertFalse(vm.state.value.screenSecurityLocked)
        vm.onAction(SafetyAction.SetScreenSecurity(true))
        assertTrue(prefs.screenSecurity.value)
        assertTrue(vm.state.value.screenSecurity)
    }

    @Test
    fun ghost_screen_security_is_on_and_locked() = runTest(dispatcher) {
        session.session.value = signedIn(AccountType.GHOST)
        val vm = viewModel()
        assertTrue(vm.state.value.isGhost)
        assertTrue(vm.state.value.screenSecurity)
        assertTrue(vm.state.value.screenSecurityLocked)
        vm.onAction(SafetyAction.SetScreenSecurity(true))
        assertFalse(prefs.screenSecurity.value) // a Ghost doesn't write the Standard preference
        assertTrue(vm.state.value.screenSecurity)
    }

    @Test
    fun ghost_cannot_turn_screen_security_off() = runTest(dispatcher) {
        prefs.setScreenSecurity(true)
        session.session.value = signedIn(AccountType.GHOST)
        val vm = viewModel()
        vm.onAction(SafetyAction.SetScreenSecurity(false))
        assertTrue(prefs.screenSecurity.value) // untouched
        assertTrue(vm.state.value.screenSecurity)
    }

    @Test
    fun panic_signs_out_in_panic_mode_once() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(SafetyAction.Panic)
        vm.onAction(SafetyAction.Panic)
        assertEquals(listOf(SignOutMode.PANIC), session.signOutModes)
        assertEquals(SessionState.SignedOut, session.session.value)
    }
}
