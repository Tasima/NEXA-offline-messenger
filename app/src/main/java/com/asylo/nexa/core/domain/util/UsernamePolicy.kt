// UsernamePolicy - Local validation rules for Standard account usernames.
package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.UsernameCheck

object UsernamePolicy {
    const val MAX_LENGTH = 32
    const val MIN_PASSWORD_LENGTH = 6

    /** Returns a failing check, or null when the name may be checked for availability. */
    fun validate(raw: String): UsernameCheck? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> UsernameCheck.Blank
            name.length > MAX_LENGTH -> UsernameCheck.TooLong
            name.startsWith(GhostHandle.PREFIX, ignoreCase = true) -> UsernameCheck.Reserved
            else -> null
        }
    }

    /** First + last name must not read as a Ghost handle, or peers would mislabel the user. */
    fun isDisplayNameAllowed(firstName: String?, lastName: String?): Boolean {
        val joined = listOfNotNull(firstName?.trim(), lastName?.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return !joined.startsWith(GhostHandle.PREFIX, ignoreCase = true)
    }
}
