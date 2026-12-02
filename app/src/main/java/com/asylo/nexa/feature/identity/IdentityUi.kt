// IdentityUi - Small pure helpers shared by the identity screens.
package com.asylo.nexa.feature.identity

/** Pure formatting helpers for identity UI (JVM-tested). */
object IdentityUi {
    private const val PREFIX_CHARS = 8
    private const val GROUP = 4

    /**
     * Bytes of a fingerprint's hex, used only as a deterministic identicon seed (the same rule the
     * Chats screens use, so a person's identicon matches everywhere). Null when there is no key.
     */
    fun identiconSeed(fingerprintHex: String?): ByteArray? =
        fingerprintHex
            ?.chunked(2)
            ?.mapNotNull { it.toIntOrNull(16)?.toByte() }
            ?.toByteArray()
            ?.takeIf { it.isNotEmpty() }

    /** "3F2A 91C0": the first 8 hex characters of a device ID. A device-ID prefix, not a fingerprint. */
    fun deviceIdPrefix(deviceId: String): String =
        deviceId.replace("-", "").uppercase().take(PREFIX_CHARS).chunked(GROUP).joinToString(" ")
}
