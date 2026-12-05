// QrPayload - Parses NEXA QR codes. Payload is the raw device id (a cross-version contract).
package com.asylo.nexa.core.domain.util

object QrPayload {
    /**
     * Device IDs are UUIDs (36 characters); older builds used other letter, digit and dash IDs.
     * Anything else (a URL, a Wi-Fi code, free text) is not a NEXA code.
     */
    private val DEVICE_ID = Regex("^[A-Za-z0-9-]{8,64}$")

    /** Returns the device id encoded in [raw] (trimmed), or null if it isn't a NEXA code. */
    fun parse(raw: String?): String? = raw?.trim()?.takeIf { DEVICE_ID.matches(it) }
}
