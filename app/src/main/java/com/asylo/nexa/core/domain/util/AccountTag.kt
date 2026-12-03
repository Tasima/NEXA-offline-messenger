// AccountTag - One-way tag of a user ID for device-wide flags that must not store the ID itself.
package com.asylo.nexa.core.domain.util

import java.security.MessageDigest

/**
 * A device-wide preference that concerns one account (for example "this account's sign-out reset
 * Trusted-only to Open") stores this tag instead of the user ID: it matches the same account on its
 * next sign-in, but a plain prefs file never names a Ghost account.
 */
object AccountTag {
    /** Lower-case hex SHA-256 of the trimmed user ID, first [LENGTH] characters. */
    fun of(userId: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(userId.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(LENGTH)

    const val LENGTH = 32
}
