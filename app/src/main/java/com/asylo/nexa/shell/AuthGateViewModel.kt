// AuthGateViewModel - Activity-scoped session gate: restore, pending deep link, per-user VM stores.
package com.asylo.nexa.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.di.AppModule
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Lives in the Activity's ViewModelStore, so it survives rotation (F2).
 *
 * - Calls [SessionRepository.restore] once at start; the splash stays up while [session] is
 *   [SessionState.Loading].
 * - Holds a pending deep link in [SavedStateHandle] (survives process death). The signed-in graph
 *   reads it through [pendingDeepLink] and clears it with [consumeDeepLink], so a link is never
 *   applied before sign-in.
 * - Owns one [ViewModelStore] per signed-in user. Every store is cleared on sign-out, stores of
 *   other users are cleared when a different user signs in, and all are cleared in [onCleared].
 */
class AuthGateViewModel(
    private val sessionRepository: SessionRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    val session: StateFlow<SessionState> = sessionRepository.session

    val pendingDeepLink: StateFlow<NotificationTarget?> =
        savedState.getStateFlow<String?>(KEY_DEEP_LINK, null)
            .map { NotificationRoute.decode(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, NotificationRoute.decode(savedState[KEY_DEEP_LINK]))

    private val userStores = mutableMapOf<String, ViewModelStore>()

    /**
     * Scopes the signed-out screens' ViewModels. Cleared as soon as someone signs in, so typed
     * credentials never outlive the onboarding flow or reappear for the next person after sign-out.
     */
    val onboardingStore = ViewModelStore()

    /**
     * While true, the signed-out graph stays on screen even after the session becomes SignedIn, so
     * GhostSetup can show its Ready step before the user taps "Enter NEXA".
     */
    val holdOnboarding: StateFlow<Boolean> = savedState.getStateFlow(KEY_HOLD_ONBOARDING, false)

    init {
        viewModelScope.launch { sessionRepository.restore() }
        viewModelScope.launch {
            session.collect { state ->
                when (state) {
                    SessionState.Loading -> Unit
                    SessionState.SignedOut -> {
                        savedState[KEY_HOLD_ONBOARDING] = false
                        clearStores(keep = null)
                    }
                    is SessionState.SignedIn -> {
                        if (!holdOnboarding.value) onboardingStore.clear()
                        clearStores(keep = state.account.userId)
                    }
                }
            }
        }
    }

    /** Keeps onboarding visible across the coming sign-in (GhostSetup calls it before creating). */
    fun holdOnboarding() {
        savedState[KEY_HOLD_ONBOARDING] = true
    }

    /** Lets the signed-in graph take over and drops the onboarding ViewModels. */
    fun releaseOnboarding() {
        savedState[KEY_HOLD_ONBOARDING] = false
        if (session.value is SessionState.SignedIn) onboardingStore.clear()
    }

    /** Whether the splash screen should stay on screen. */
    fun isLoading(): Boolean = session.value is SessionState.Loading

    /** Stores a validated deep link; it is applied once the user is signed in. */
    fun onDeepLink(target: NotificationTarget?) {
        if (target != null) savedState[KEY_DEEP_LINK] = NotificationRoute.encode(target)
    }

    fun consumeDeepLink() {
        savedState[KEY_DEEP_LINK] = null
    }

    /** The ViewModelStore that scopes every screen ViewModel of [userId]'s session. */
    fun viewModelStoreFor(userId: String): ViewModelStore =
        userStores.getOrPut(userId) { ViewModelStore() }

    /** Visible for tests: user IDs that currently own a store. */
    internal val storeOwners: Set<String> get() = userStores.keys.toSet()

    private fun clearStores(keep: String?) {
        val iterator = userStores.entries.iterator()
        while (iterator.hasNext()) {
            val (userId, store) = iterator.next()
            if (userId != keep) {
                store.clear()
                iterator.remove()
            }
        }
    }

    override fun onCleared() {
        clearStores(keep = null)
        onboardingStore.clear()
    }

    companion object {
        private const val KEY_DEEP_LINK = "pending_deep_link"
        private const val KEY_HOLD_ONBOARDING = "hold_onboarding"

        val Factory = viewModelFactory {
            initializer { AuthGateViewModel(AppModule.sessionRepository, createSavedStateHandle()) }
        }
    }
}
