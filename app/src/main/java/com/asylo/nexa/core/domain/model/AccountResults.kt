// AccountResults - Outcomes of account operations exposed by AccountRepository.
package com.asylo.nexa.core.domain.model

sealed class RegistrationResult {
    data class Success(val user: UserEntity) : RegistrationResult()
    data object UsernameTaken : RegistrationResult()
    data object InvalidInput : RegistrationResult()
    data object Failure : RegistrationResult()
}

sealed class AuthenticationResult {
    data class Success(val user: UserEntity) : AuthenticationResult()
    data object UserNotFound : AuthenticationResult()
    data object InvalidCredentials : AuthenticationResult()
}

sealed class ProfileUpdateResult {
    data class Success(val user: UserEntity) : ProfileUpdateResult()
    data object UsernameTaken : ProfileUpdateResult()
    data object InvalidInput : ProfileUpdateResult()
    data object NotLoggedIn : ProfileUpdateResult()
    data object Failure : ProfileUpdateResult()
}

sealed class PasswordChangeResult {
    data object Success : PasswordChangeResult()
    data object IncorrectPassword : PasswordChangeResult()
    data object TooShort : PasswordChangeResult()
    data object NotLoggedIn : PasswordChangeResult()
    data object Failure : PasswordChangeResult()
}
