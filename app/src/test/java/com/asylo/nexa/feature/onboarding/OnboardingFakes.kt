// OnboardingFakes - Scriptable SessionRepository / IdentityRepository fakes for onboarding tests.
package com.asylo.nexa.feature.onboarding

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.data.session.CallLog
import com.asylo.nexa.data.session.FakeIdentity
import com.asylo.nexa.data.session.user
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

fun ghostAccount(handle: String = "ghost-0123456789") =
    LocalAccount(userId = "id-$handle", username = handle, displayName = handle, type = AccountType.GHOST, hasPhoto = false)

/** Records every call in [log] (shared with the test) and answers with the scripted results. */
class ScriptedSession(
    initial: SessionState = SessionState.SignedOut,
    val log: MutableList<String> = mutableListOf(),
) : SessionRepository {
    override val session = MutableStateFlow(initial)
    override val activeUserId = MutableStateFlow<String?>(null)

    val checked = mutableListOf<String>()
    var checkAnswer: (String) -> UsernameCheck = { UsernameCheck.Available }

    data class Credentials(val username: String, val password: String, val rememberMe: Boolean)

    val signIns = mutableListOf<Credentials>()
    var signInAnswer: AuthenticationResult = AuthenticationResult.InvalidCredentials
    val registrations = mutableListOf<Credentials>()
    var registerAnswer: RegistrationResult = RegistrationResult.Success(user("id-new", "new"))

    var ghostStatusAnswer: GhostStatus = GhostStatus.None
    val ghostCalls = mutableListOf<Boolean>()
    val ghostAnswers = ArrayDeque<GhostResult>()

    /** When set, continueAsGhost suspends until it completes. */
    var ghostGate: CompletableDeferred<Unit>? = null

    override suspend fun restore(): SessionState = session.value

    override suspend fun checkUsername(name: String, excludeUserId: String?): UsernameCheck {
        checked += name
        return checkAnswer(name)
    }

    override suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult {
        signIns += Credentials(username, password, rememberMe)
        return signInAnswer
    }

    override suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult {
        registrations += Credentials(username, password, rememberMe)
        return registerAnswer
    }

    override suspend fun ghostStatus(): GhostStatus = ghostStatusAnswer

    override suspend fun continueAsGhost(newIdentity: Boolean): GhostResult {
        log += "continueAsGhost($newIdentity)"
        ghostCalls += newIdentity
        ghostGate?.await()
        val result = ghostAnswers.removeFirstOrNull() ?: GhostResult.Ready(ghostAccount())
        if (result is GhostResult.Ready) session.value = SessionState.SignedIn(result.account)
        return result
    }

    override suspend fun refreshAccount() = Unit

    override suspend fun signOut(mode: SignOutMode) {
        session.value = SessionState.SignedOut
    }
}

/** IdentityRepository whose device public key is [publicKey]; everything else is inert. */
class KeyedIdentity(private val publicKey: ByteArray?) : IdentityRepository by FakeIdentity(CallLog()) {
    override fun getDevicePublicKey(): ByteArray? = publicKey
}

class FakeDeviceStatus(initial: DeviceStatus = DeviceStatus(bluetoothEnabled = true, locationEnabled = true)) :
    DeviceStatusRepository {
    override val status = MutableStateFlow(initial)
}
