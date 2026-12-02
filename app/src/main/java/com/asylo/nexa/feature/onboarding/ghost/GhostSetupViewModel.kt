// GhostSetupViewModel - Ghost intro, single-flight create / resume, Ready and Error steps.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Drives GhostSetup (blueprint 5.3).
 *
 * - Create, Start new and Resume run one at a time (a [Mutex] guards the flight) and show
 *   Creating for at least [minCreatingMillis] so the step never flashes.
 * - `onCreateStarted` (passed with the action) is called synchronously, on the caller's thread,
 *   before `continueAsGhost` runs: the shell then keeps this screen on top across the sign-in.
 *   When the flight ends without a Ghost session, [GhostSetupEvent.ReleaseHold] asks the route to
 *   release that hold again.
 * - Process death: if the session comes back as a Ghost, the screen resumes at Ready; otherwise it
 *   starts at Intro (offering Resume when the vault exists).
 */
class GhostSetupViewModel(
    private val sessionRepository: SessionRepository,
    private val identityRepository: IdentityRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val minCreatingMillis: Long = MIN_CREATING_MS,
) : ViewModel() {

    private val mutableState = MutableStateFlow<GhostSetupUiState>(GhostSetupUiState.Loading)
    val state: StateFlow<GhostSetupUiState> =
        mutableState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), mutableState.value)

    private val eventChannel = Channel<GhostSetupEvent>(Channel.BUFFERED)
    val events: Flow<GhostSetupEvent> = eventChannel.receiveAsFlow()

    private val flight = Mutex()
    private var lastNewIdentity = true

    init {
        viewModelScope.launch { load() }
    }

    /**
     * @param onCreateStarted called right before a create / resume flight starts (never when the
     *   action is ignored).
     */
    fun onAction(action: GhostSetupAction, onCreateStarted: () -> Unit = {}) {
        val current = mutableState.value
        when (action) {
            is GhostSetupAction.Acknowledge -> updateIntro { it.copy(acknowledged = action.checked) }
            GhostSetupAction.Create ->
                if (current is GhostSetupUiState.Intro && current.acknowledged && current.resumable == null) {
                    start(newIdentity = true, onCreateStarted = onCreateStarted)
                }
            GhostSetupAction.Resume ->
                if (current is GhostSetupUiState.Intro && current.resumable != null) {
                    start(newIdentity = false, onCreateStarted = onCreateStarted)
                }
            GhostSetupAction.StartNew ->
                if (current is GhostSetupUiState.Intro && current.acknowledged) {
                    updateIntro { it.copy(confirmStartNew = true) }
                }
            GhostSetupAction.ConfirmStartNew ->
                if (current is GhostSetupUiState.Intro && current.confirmStartNew) {
                    start(newIdentity = true, onCreateStarted = onCreateStarted)
                }
            GhostSetupAction.DismissStartNew -> updateIntro { it.copy(confirmStartNew = false) }
            GhostSetupAction.TryAgain ->
                if (current is GhostSetupUiState.Error) start(lastNewIdentity, onCreateStarted)
        }
    }

    private suspend fun load() {
        val session = sessionRepository.session.value
        if (session is SessionState.SignedIn) {
            if (session.account.type == AccountType.GHOST) {
                mutableState.value = readyFor(session.account)
            } else {
                // A Standard session has nothing to show here: let the signed-in graph take over.
                eventChannel.send(GhostSetupEvent.ReleaseHold)
            }
            return
        }
        val status = try {
            sessionRepository.ghostStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            GhostStatus.None
        }
        mutableState.value = GhostSetupUiState.Intro(
            resumable = (status as? GhostStatus.Resumable)?.let { ResumableGhostUi(it.shortFingerprint) },
        )
    }

    private fun start(newIdentity: Boolean, onCreateStarted: () -> Unit) {
        if (!flight.tryLock()) return
        val before = mutableState.value
        lastNewIdentity = newIdentity
        mutableState.value = GhostSetupUiState.Creating
        onCreateStarted()
        viewModelScope.launch {
            try {
                val result = coroutineScope {
                    val minimum = launch { delay(minCreatingMillis) }
                    sessionRepository.continueAsGhost(newIdentity).also { minimum.join() }
                }
                onResult(result, before)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fail(GhostSetupError.RegistrationFailed)
            } finally {
                flight.unlock()
            }
        }
    }

    private suspend fun onResult(result: GhostResult, before: GhostSetupUiState) {
        when (result) {
            is GhostResult.Ready -> mutableState.value = readyFor(result.account)
            GhostResult.SecureStorageUnavailable -> fail(GhostSetupError.SecureStorageUnavailable)
            GhostResult.Failed -> fail(GhostSetupError.RegistrationFailed)
            GhostResult.Orphaned -> {
                // The vault pointed at an account that no longer exists; it was cleared.
                val acknowledged = (before as? GhostSetupUiState.Intro)?.acknowledged ?: false
                mutableState.value = GhostSetupUiState.Intro(acknowledged = acknowledged, resumable = null)
                eventChannel.send(GhostSetupEvent.ShowMessage(UiText.Res(R.string.ghost_setup_orphaned)))
                eventChannel.send(GhostSetupEvent.ReleaseHold)
            }
        }
    }

    private suspend fun fail(reason: GhostSetupError) {
        mutableState.value = GhostSetupUiState.Error(reason)
        eventChannel.send(GhostSetupEvent.ReleaseHold)
    }

    private suspend fun readyFor(account: LocalAccount): GhostSetupUiState.Ready {
        val key = withContext(ioDispatcher) { runCatching { identityRepository.getDevicePublicKey() }.getOrNull() }
        val fingerprint = KeyFingerprint.ofOrNull(key)?.let { FingerprintUi(it.hex) }
        return GhostSetupUiState.Ready(fingerprint = fingerprint, handle = account.username)
    }

    private fun updateIntro(transform: (GhostSetupUiState.Intro) -> GhostSetupUiState.Intro) {
        mutableState.update { if (it is GhostSetupUiState.Intro) transform(it) else it }
    }

    companion object {
        const val MIN_CREATING_MS = 600L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
