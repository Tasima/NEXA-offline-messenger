// AboutViewModel - About state: own device fingerprint (signed in only) and the protection sheet.
package com.asylo.nexa.feature.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

class AboutViewModel(
    sessionRepository: SessionRepository,
    private val identityRepository: IdentityRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val sheetOpen = MutableStateFlow(false)

    private val fingerprint = sessionRepository.session
        .map { it is SessionState.SignedIn }
        .distinctUntilChanged()
        .map { signedIn -> if (signedIn) readFingerprint() else null }

    val state: StateFlow<AboutUiState> = combine(fingerprint, sheetOpen) { fp, open ->
        AboutUiState(ownFingerprint = fp, showProtectionSheet = open)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AboutUiState())

    fun onAction(action: AboutAction) {
        sheetOpen.value = action == AboutAction.OpenProtection
    }

    private suspend fun readFingerprint(): FingerprintUi? = withContext(ioDispatcher) {
        val key = runCatching { identityRepository.getDevicePublicKey() }.getOrNull()
        KeyFingerprint.ofOrNull(key)?.let { FingerprintUi(it.hex) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
