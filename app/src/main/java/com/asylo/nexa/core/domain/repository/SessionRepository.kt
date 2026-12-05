// SessionRepository - Who is signed in on this phone, and how accounts sign in and out.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UsernameCheck
import kotlinx.coroutines.flow.StateFlow

interface SessionRepository {
    val session: StateFlow<SessionState>

    /** Source of truth for the active owner id; null while signed out. */
    val activeUserId: StateFlow<String?>

    /** Restores a remembered account at startup; otherwise reports [SessionState.SignedOut]. */
    suspend fun restore(): SessionState

    suspend fun checkUsername(name: String, excludeUserId: String? = null): UsernameCheck

    /** Passwords are passed through untouched (never trimmed). */
    suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult

    suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult

    suspend fun ghostStatus(): GhostStatus

    suspend fun continueAsGhost(newIdentity: Boolean): GhostResult

    /** Re-reads the signed-in account (after a profile edit). */
    suspend fun refreshAccount()

    suspend fun signOut(mode: SignOutMode = SignOutMode.NORMAL)
}
