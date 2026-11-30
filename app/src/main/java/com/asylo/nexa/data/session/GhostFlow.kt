// GhostFlow - Crash-safe creation and resumption of the local Ghost account.
package com.asylo.nexa.data.session

import android.util.Base64
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.util.GhostHandle
import com.asylo.nexa.data.DataLog
import com.asylo.nexa.data.local.GhostCredentialStore
import java.security.SecureRandom

/**
 * Order matters so a crash at any step leaves a state the next attempt can handle:
 * 1. vault exists and not "new": resume by user id, else by handle + secret; an unknown user means
 *    the vault is orphaned and is cleared;
 * 2. otherwise generate a handle and a 32-byte secret;
 * 3. write handle and secret to the vault (fails without secure storage);
 * 4. register, re-rolling the handle up to [MAX_ATTEMPTS] times on a taken name;
 * 5. write the user id;
 * 6-8. the caller remembers the user, initialises keys and switches the owner.
 */
internal class GhostFlow(
    private val accounts: AccountRepository,
    private val vault: GhostCredentialStore,
    private val random: SecureRandom,
    private val secretEncoder: (ByteArray) -> String = ::encodeSecret,
) {
    companion object {
        const val MAX_ATTEMPTS = 5
        const val SECRET_BYTES = 32
        private const val TAG = "GhostFlow"

        fun encodeSecret(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    suspend fun run(
        newIdentity: Boolean,
        signIn: suspend (UserEntity) -> SessionState.SignedIn,
    ): GhostResult {
        val existing = vault.read()
        if (existing != null && !newIdentity) {
            val user = existing.userId?.let { accounts.restoreRememberedUser(it) }
                ?: when (val auth = accounts.authenticateUser(existing.handle, existing.secret)) {
                    is AuthenticationResult.Success -> auth.user.also { if (existing.userId == null) vault.writeUserId(it.id) }
                    AuthenticationResult.UserNotFound -> {
                        vault.clear()
                        return GhostResult.Orphaned
                    }
                    AuthenticationResult.InvalidCredentials -> return GhostResult.Failed
                }
            return GhostResult.Ready(signIn(user).account)
        }

        val secret = secretEncoder(ByteArray(SECRET_BYTES).also(random::nextBytes))
        repeat(MAX_ATTEMPTS) {
            val handle = GhostHandle.generate(random)
            try {
                vault.writeCredentials(handle, secret)
            } catch (e: Exception) {
                DataLog.e(TAG, "Cannot write the Ghost vault", e)
                return GhostResult.SecureStorageUnavailable
            }
            when (val registration = accounts.registerUser(handle, secret)) {
                is RegistrationResult.Success -> {
                    vault.writeUserId(registration.user.id)
                    return GhostResult.Ready(signIn(registration.user).account)
                }
                RegistrationResult.UsernameTaken -> Unit // re-roll the handle
                RegistrationResult.InvalidInput, RegistrationResult.Failure -> {
                    vault.clear()
                    return GhostResult.Failed
                }
            }
        }
        vault.clear()
        return GhostResult.Failed
    }
}
