// IdenticonSeed - The one rule that turns a key fingerprint into PeerAvatar identicon bits.
package com.asylo.nexa.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Identicon seed for `PeerAvatar`: the bytes of a key fingerprint's hex, i.e. the SHA-256 of the
 * peer's public key (`KeyFingerprint.hex`). Every screen that draws a person's avatar (Chats rows,
 * New chat sheet, Chat top bar, Nearby, Connectivity & power, PeerDetail, You) goes through this,
 * so one key always shows one identicon. UI state carries the hex (comparable), never key bytes.
 *
 * Null (so `PeerAvatar` falls back to initials) when there is no key, or when the hex is empty,
 * odd-length or not hex. A recognition aid only: verification always compares codes.
 */
fun identiconSeedOf(fingerprintHex: String?): ByteArray? {
    if (fingerprintHex.isNullOrEmpty() || fingerprintHex.length % 2 != 0) return null
    val bytes = ByteArray(fingerprintHex.length / 2)
    for (i in bytes.indices) {
        val high = Character.digit(fingerprintHex[i * 2], HEX_RADIX)
        val low = Character.digit(fingerprintHex[i * 2 + 1], HEX_RADIX)
        if (high < 0 || low < 0) return null
        bytes[i] = (high * HEX_RADIX + low).toByte()
    }
    return bytes
}

/** [identiconSeedOf], remembered per fingerprint. */
@Composable
fun rememberIdenticonSeed(fingerprintHex: String?): ByteArray? =
    remember(fingerprintHex) { identiconSeedOf(fingerprintHex) }

private const val HEX_RADIX = 16
