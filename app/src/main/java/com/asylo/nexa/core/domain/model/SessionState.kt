// SessionState - Who is signed in, observed by the app shell.
package com.asylo.nexa.core.domain.model

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val account: LocalAccount) : SessionState
}

enum class AccountType { STANDARD, GHOST }

data class LocalAccount(
    val userId: String,
    val username: String,
    val displayName: String,
    val type: AccountType,
    val hasPhoto: Boolean,
    /** False when this sign-in could not set up the device's encryption keys (encrypted chats are unavailable). */
    val keysReady: Boolean = true,
)

sealed interface GhostStatus {
    data object None : GhostStatus
    data class Resumable(val shortFingerprint: String?) : GhostStatus
}

sealed interface GhostResult {
    data class Ready(val account: LocalAccount) : GhostResult
    data object SecureStorageUnavailable : GhostResult
    data object Orphaned : GhostResult
    data object Failed : GhostResult
}

enum class SignOutMode { NORMAL, PANIC }
