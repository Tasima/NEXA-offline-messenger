// ShellFakes - In-memory fakes for the app shell's dependencies.
package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.data.session.FakeUiPrefs
import kotlinx.coroutines.flow.MutableStateFlow

fun account(userId: String = "user-1", type: AccountType = AccountType.STANDARD) =
    LocalAccount(userId = userId, username = "amara", displayName = "Amara", type = type, hasPhoto = false)

/** Session whose state tests drive directly; [restore] only counts calls. */
class FakeSessionRepository(initial: SessionState = SessionState.Loading) : SessionRepository {
    override val session = MutableStateFlow(initial)
    override val activeUserId = MutableStateFlow<String?>(null)
    var restoreCalls = 0
        private set

    override suspend fun restore(): SessionState {
        restoreCalls++
        return session.value
    }

    override suspend fun checkUsername(name: String, excludeUserId: String?) = UsernameCheck.Available
    override suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult =
        throw UnsupportedOperationException()
    override suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult =
        throw UnsupportedOperationException()
    override suspend fun ghostStatus(): GhostStatus = GhostStatus.None
    override suspend fun continueAsGhost(newIdentity: Boolean): GhostResult = GhostResult.Failed
    override suspend fun refreshAccount() = Unit
    override suspend fun signOut(mode: SignOutMode) {
        session.value = SessionState.SignedOut
    }
}

class FakeMeshController : MeshController {
    override val status = MutableStateFlow(MeshStatus())
    var ensureStartedCalls = 0
        private set

    override fun ensureStarted() {
        ensureStartedCalls++
    }
    override suspend fun restartDiscovery() = Unit
    override suspend fun restartAll() = Unit
    override fun setAdvertisingPaused(paused: Boolean) = Unit
    override fun setDiscoveryPaused(paused: Boolean) = Unit
    override suspend fun disconnect(deviceId: String) = Unit
    override suspend fun stopForSignOut() = Unit
}

class FakeShell(knownPeers: Set<String> = emptySet()) {
    val device = MutableStateFlow(DeviceStatus(batteryPercent = 80, bluetoothEnabled = true, wifiEnabled = true))
    val connectivity = MutableStateFlow(ConnectivityState())
    val mesh = FakeMeshController()
    val prefs = FakeUiPrefs().apply { setPermissionsPrimerDone(true) }
    val deps = ShellDependencies(
        deviceStatus = device,
        connectivity = connectivity,
        meshController = mesh,
        uiPreferences = prefs,
        peerExists = { id, _ -> id in knownPeers },
    )
}
