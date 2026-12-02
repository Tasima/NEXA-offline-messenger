package com.asylo.nexa.feature.settings

import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.data.session.FakeUiPrefs
import com.asylo.nexa.feature.peers.FakeKeys
import com.asylo.nexa.feature.peers.FakeSession
import com.asylo.nexa.feature.peers.FakeSettingsRepository
import com.asylo.nexa.feature.peers.OWNER
import com.asylo.nexa.feature.peers.key
import com.asylo.nexa.feature.peers.signedIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
class SettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val session = FakeSession()
    private val settings = FakeSettingsRepository()
    private val keys = FakeKeys()
    private val prefs = FakeUiPrefs()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SettingsViewModel {
        val vm = SettingsViewModel(session, settings, keys, prefs, dispatcher)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test
    fun standard_account_maps_name_and_remember_me() = runTest(dispatcher) {
        settings.rememberMe = true
        settings.rememberedId = OWNER
        val vm = viewModel()
        val state = vm.state.value
        assertEquals("Amara Okafor", state.account?.displayName)
        assertEquals("amara", state.account?.username)
        assertFalse(state.account!!.isGhost)
        assertNull(state.account?.ghostKey)
        assertTrue(state.rememberMe)
        assertFalse(state.rememberMeLocked)
    }

    @Test
    fun remember_me_belongs_to_the_remembered_user_only() = runTest(dispatcher) {
        settings.rememberMe = true
        settings.rememberedId = "someone-else"
        val vm = viewModel()
        assertFalse(vm.state.value.rememberMe)
    }

    @Test
    fun stay_signed_in_writes_both_preferences() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(SettingsAction.SetRememberMe(true))
        assertTrue(settings.rememberMe)
        assertEquals(OWNER, settings.rememberedId)
        assertTrue(vm.state.value.rememberMe)

        vm.onAction(SettingsAction.SetRememberMe(false))
        assertFalse(settings.rememberMe)
        assertNull(settings.rememberedId)
        assertFalse(vm.state.value.rememberMe)
    }

    @Test
    fun ghost_shows_the_device_fingerprint_and_locks_remember_me() = runTest(dispatcher) {
        session.session.value = signedIn(AccountType.GHOST)
        settings.rememberMe = true
        settings.rememberedId = OWNER
        val vm = viewModel()
        val state = vm.state.value
        assertTrue(state.account!!.isGhost)
        assertEquals(GhostKeyUi.Ready(FingerprintUi(KeyFingerprint.of(key(9)).hex)), state.account?.ghostKey)
        assertTrue(state.rememberMe)
        assertTrue(state.rememberMeLocked)

        vm.onAction(SettingsAction.SetRememberMe(false))
        // Untouched: Ghost always stays signed in.
        assertTrue(settings.rememberMe)
        assertEquals(OWNER, settings.rememberedId)
        assertTrue(vm.state.value.rememberMe)
    }

    @Test
    fun ghost_key_is_loading_until_read_then_missing_when_absent() = runTest(dispatcher) {
        session.session.value = signedIn(AccountType.GHOST)
        keys.deviceKey = null
        val io = StandardTestDispatcher(testScheduler)
        val vm = SettingsViewModel(session, settings, keys, prefs, io)
        backgroundScope.launch { vm.state.collect {} }
        assertEquals(GhostKeyUi.Loading, vm.state.value.account?.ghostKey)
        advanceUntilIdle()
        assertEquals(GhostKeyUi.Missing, vm.state.value.account?.ghostKey)
    }

    @Test
    fun security_mode_and_reduce_motion_follow_their_sources() = runTest(dispatcher) {
        val vm = viewModel()
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)
        assertEquals(MessagingSecurityMode.REQUIRE_TRUSTED, vm.state.value.securityMode)
        vm.onAction(SettingsAction.SetReduceMotion(ReduceMotion.On))
        assertEquals(ReduceMotion.On, prefs.reduceMotion.value)
        assertEquals(ReduceMotion.On, vm.state.value.reduceMotion)
    }

    @Test
    fun logout_asks_then_signs_out_normally() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(SettingsAction.LogoutClicked)
        assertTrue(vm.state.value.showLogoutConfirm)
        vm.onAction(SettingsAction.DismissLogout)
        assertFalse(vm.state.value.showLogoutConfirm)
        assertTrue(session.signOutModes.isEmpty())

        vm.onAction(SettingsAction.LogoutClicked)
        vm.onAction(SettingsAction.ConfirmLogout)
        vm.onAction(SettingsAction.ConfirmLogout)
        assertEquals(listOf(SignOutMode.NORMAL), session.signOutModes)
        assertEquals(SessionState.SignedOut, session.session.value)
        assertFalse(vm.state.value.showLogoutConfirm)
    }
}
