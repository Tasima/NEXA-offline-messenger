package com.asylo.nexa.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.navigation.NotificationTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.reflect.KClass

@OptIn(ExperimentalCoroutinesApi::class)
class AuthGateViewModelTest {

    private class Probe : ViewModel() {
        var cleared = false
        override fun onCleared() {
            cleared = true
        }
    }

    private val probeFactory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T = Probe() as T
    }

    private val session = FakeSessionRepository(SessionState.Loading)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun probeIn(gate: AuthGateViewModel, userId: String): Probe =
        ViewModelProvider.create(gate.viewModelStoreFor(userId), probeFactory)[Probe::class]

    @Test
    fun restores_once_and_reports_loading_until_the_session_resolves() {
        val gate = AuthGateViewModel(session, SavedStateHandle())
        assertEquals(1, session.restoreCalls)
        assertTrue(gate.isLoading())
        session.session.value = SessionState.SignedOut
        assertFalse(gate.isLoading())
    }

    @Test
    fun deep_link_is_parked_until_consumed_and_survives_recreation() {
        val handle = SavedStateHandle()
        val gate = AuthGateViewModel(session, handle)
        gate.onDeepLink(null)
        assertNull(gate.pendingDeepLink.value)
        val target = NotificationTarget.Chat("3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6")
        gate.onDeepLink(target)
        assertEquals(target, gate.pendingDeepLink.value)

        val recreated = AuthGateViewModel(session, handle)
        assertEquals(target, recreated.pendingDeepLink.value)
        recreated.consumeDeepLink()
        assertNull(recreated.pendingDeepLink.value)
    }

    @Test
    fun a_link_that_arrives_while_signed_out_is_dropped() {
        session.session.value = SessionState.SignedOut
        val gate = AuthGateViewModel(session, SavedStateHandle())
        gate.onDeepLink(NotificationTarget.Chat("3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"))
        assertNull(gate.pendingDeepLink.value)

        session.session.value = SessionState.SignedIn(account("u1"))
        assertNull(gate.pendingDeepLink.value)
    }

    @Test
    fun a_link_parked_while_loading_survives_sign_in_but_not_a_signed_out_restore() {
        val handle = SavedStateHandle()
        val gate = AuthGateViewModel(session, handle)
        val target = NotificationTarget.Conversations
        gate.onDeepLink(target)
        session.session.value = SessionState.SignedIn(account("u1"))
        assertEquals(target, gate.pendingDeepLink.value)

        val coldStart = FakeSessionRepository(SessionState.Loading)
        val other = AuthGateViewModel(coldStart, SavedStateHandle())
        other.onDeepLink(target)
        coldStart.session.value = SessionState.SignedOut
        assertNull(other.pendingDeepLink.value)
    }

    @Test
    fun signing_out_drops_a_link_not_yet_applied() {
        val handle = SavedStateHandle()
        session.session.value = SessionState.SignedIn(account("u1"))
        val gate = AuthGateViewModel(session, handle)
        gate.onDeepLink(NotificationTarget.Chat("3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"))

        session.session.value = SessionState.SignedOut
        assertNull(gate.pendingDeepLink.value)
        session.session.value = SessionState.SignedIn(account("u2"))
        assertNull(gate.pendingDeepLink.value)
        assertNull(AuthGateViewModel(session, handle).pendingDeepLink.value)
    }

    @Test
    fun sign_out_clears_every_session_store() {
        session.session.value = SessionState.SignedIn(account("u1"))
        val gate = AuthGateViewModel(session, SavedStateHandle())
        val probe = probeIn(gate, "u1")
        assertEquals(setOf("u1"), gate.storeOwners)

        session.session.value = SessionState.SignedOut
        assertTrue(probe.cleared)
        assertTrue(gate.storeOwners.isEmpty())
    }

    @Test
    fun another_user_signing_in_clears_the_previous_users_store() {
        session.session.value = SessionState.SignedIn(account("u1"))
        val gate = AuthGateViewModel(session, SavedStateHandle())
        val first = probeIn(gate, "u1")
        session.session.value = SessionState.SignedIn(account("u2"))
        val second = probeIn(gate, "u2")
        assertTrue(first.cleared)
        assertFalse(second.cleared)
        assertEquals(setOf("u2"), gate.storeOwners)
    }

    private fun onboardingProbe(gate: AuthGateViewModel): Probe =
        ViewModelProvider.create(gate.onboardingStore, probeFactory)[Probe::class]

    @Test
    fun signing_in_clears_the_onboarding_store_so_credentials_never_outlive_onboarding() {
        session.session.value = SessionState.SignedOut
        val gate = AuthGateViewModel(session, SavedStateHandle())
        val probe = onboardingProbe(gate)
        session.session.value = SessionState.SignedIn(account("u1"))
        assertTrue(probe.cleared)
    }

    @Test
    fun ghost_hold_keeps_onboarding_until_released_and_resets_on_sign_out() {
        session.session.value = SessionState.SignedOut
        val gate = AuthGateViewModel(session, SavedStateHandle())
        val probe = onboardingProbe(gate)
        gate.holdOnboarding()
        session.session.value = SessionState.SignedIn(account("g1"))
        assertTrue(gate.holdOnboarding.value)
        assertFalse(probe.cleared)

        gate.releaseOnboarding()
        assertFalse(gate.holdOnboarding.value)
        assertTrue(probe.cleared)

        gate.holdOnboarding()
        session.session.value = SessionState.SignedOut
        assertFalse(gate.holdOnboarding.value)
    }

    @Test
    fun the_same_store_is_returned_for_the_same_user() {
        session.session.value = SessionState.SignedIn(account("u1"))
        val gate = AuthGateViewModel(session, SavedStateHandle())
        assertTrue(gate.viewModelStoreFor("u1") === gate.viewModelStoreFor("u1"))
    }
}
