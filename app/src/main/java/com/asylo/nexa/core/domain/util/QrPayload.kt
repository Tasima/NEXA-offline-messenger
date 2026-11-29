// QrPayload - Parses NEXA QR codes. Payload is the raw device id (a cross-version contract).
package com.asylo.nexa.core.domain.util

import java.util.UUID

object QrPayload {
    private val DEVICE_ID = Regex("^[a-fA-F0-9-]{8,}$")

    /** Returns the device id encoded in [raw], or null if it isn't a NEXA code. */
    fun parse(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.length < 8) return null
        val uuid = runCatching { UUID.fromString(text) }.isSuccess
        return text.takeIf { uuid || DEVICE_ID.matches(it) || it.length >= 16 }
    }
}
