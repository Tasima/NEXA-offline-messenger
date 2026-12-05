// IdenticonSeed - The one rule that turns a key fingerprint into PeerAvatar identicon bits.
package com.asylo.nexa.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics

/**
 * Identicon seed for `PeerAvatar`: the bytes of a key fingerprint's hex (`KeyFingerprint.hex`,
 * the SHA-256 of a public key). UI state carries the hex (comparable), never key bytes.
 *
 * One source for every peer avatar (Chats rows, New chat sheet, Chat top bar, Nearby,
 * Connectivity & power, PeerDetail): the signed-in account's stored profile key for that peer
 * (its `peers` row `publicKey`). Never the key store's key or one only the transport reported,
 * even where the fingerprint TEXT shows that key (Chat, PeerDetail and Verify show the key messages
 * are encrypted to), so one peer always shows one identicon. Peer avatars draw through
 * [rememberIdenticon]. You uses this phone's own key.
 *
 * Null (so `PeerAvatar` falls back to initials) when there is no profile key, or when the hex is
 * empty, odd-length or not hex. A recognition aid only: verification always compares codes.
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

/**
 * Semantics of a peer avatar: the fingerprint hex its identicon is drawn from. Accessibility
 * services don't read it (the avatar is decorative); tests use it to check which key an avatar
 * shows.
 */
val IdenticonKeyHex = SemanticsPropertyKey<String>("IdenticonKeyHex")
private var SemanticsPropertyReceiver.identiconKeyHex by IdenticonKeyHex

/**
 * A peer avatar's identicon: pass [seed] as `PeerAvatar(seed = ...)` and [modifier] as its
 * `modifier`. [modifier] records the key hex the seed came from ([IdenticonKeyHex]); both come
 * from one input, so checking the recorded key checks the seed. Nothing is recorded without a seed.
 */
@Stable
class Identicon internal constructor(val seed: ByteArray?, val modifier: Modifier)

/** [identiconSeedOf] for [fingerprintHex] and its [IdenticonKeyHex] record, remembered per fingerprint. */
@Composable
fun rememberIdenticon(fingerprintHex: String?): Identicon = remember(fingerprintHex) {
    val seed = identiconSeedOf(fingerprintHex)
    val recorded = fingerprintHex?.takeIf { seed != null }
    Identicon(
        seed = seed,
        modifier = if (recorded != null) Modifier.semantics { identiconKeyHex = recorded } else Modifier,
    )
}

private const val HEX_RADIX = 16
