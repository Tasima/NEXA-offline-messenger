// KeyFingerprint - Key-only fingerprint for identifying and verifying a device.
package com.asylo.nexa.core.domain.util

import java.security.MessageDigest

/**
 * Upper-case hex SHA-256 of a raw X25519 public key, grouped in fours.
 *
 * Deliberately separate from [com.asylo.nexa.core.domain.model.PeerProfile.computeIdentityFingerprint],
 * which mixes in the display name and is stored in `peers.identity_hash` (a storage contract).
 */
@JvmInline
value class KeyFingerprint(val hex: String) {
    val groups: List<String> get() = hex.chunked(GROUP)

    /** 16 hex chars: list rows, subtitles. */
    val short: String get() = groups.take(4).joinToString(SEP)

    /** 32 hex chars: side-by-side verification. */
    val verify: String get() = groups.take(8).joinToString(SEP)

    /** All 64 hex chars. */
    val full: String get() = groups.joinToString(SEP)

    companion object {
        const val GROUP = 4
        const val SEP = " "

        fun of(publicKey: ByteArray): KeyFingerprint {
            val digest = MessageDigest.getInstance("SHA-256").digest(publicKey)
            return KeyFingerprint(digest.joinToString("") { "%02X".format(it) })
        }

        fun ofOrNull(publicKey: ByteArray?): KeyFingerprint? =
            publicKey?.takeIf { it.isNotEmpty() }?.let(::of)
    }
}
