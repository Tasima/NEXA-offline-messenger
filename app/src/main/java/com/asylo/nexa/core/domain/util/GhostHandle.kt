// GhostHandle - Format of auto-generated Ghost account usernames (a cross-device contract).
package com.asylo.nexa.core.domain.util

import java.security.SecureRandom

object GhostHandle {
    const val PREFIX = "ghost-"
    private const val HEX_CHARS = 10 // 40 bits
    private val PATTERN = Regex("^ghost-[0-9a-f]{$HEX_CHARS}$", RegexOption.IGNORE_CASE)

    fun generate(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(HEX_CHARS / 2).also(random::nextBytes)
        return PREFIX + bytes.joinToString("") { "%02x".format(it) }
    }

    fun isGhostHandle(name: String?): Boolean = name != null && PATTERN.matches(name.trim())
}
