// AccountRepository - Local user accounts: registration, login, profile and the session owner.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.UserEntity

interface AccountRepository {
    fun setActiveOwnerUserId(userId: String?)
    suspend fun getActiveOwnerUserId(): String?

    suspend fun registerUser(
        username: String,
        rawPassword: String,
        deviceInfo: String? = null
    ): RegistrationResult

    suspend fun authenticateUser(username: String, rawPassword: String): AuthenticationResult
    suspend fun getCurrentUser(): UserEntity?

    /** True when no other account uses [username]; [excludeUserId]'s own row does not count. */
    suspend fun isUsernameAvailable(username: String, excludeUserId: String? = null): Boolean
    suspend fun restoreRememberedUser(userId: String): UserEntity?
    suspend fun logoutCurrentUser()

    suspend fun updateCurrentUserProfile(
        username: String,
        firstName: String?,
        lastName: String?,
        profilePicture: ByteArray?
    ): ProfileUpdateResult

    suspend fun changeCurrentUserPassword(currentPassword: String, newPassword: String): PasswordChangeResult
}
