// IdentityDisplay - How a person is titled in the UI (name + fingerprint, or fingerprint only).
package com.asylo.nexa.core.domain.util

data class IdentityLabel(
    val title: String,
    val titleIsFingerprint: Boolean,
    /** Short fingerprint shown under a name; null when the title already is the fingerprint. */
    val fingerprintSubtitle: String?,
    val isGhost: Boolean,
)

object IdentityDisplay {
    fun labelFor(displayName: String?, fingerprint: KeyFingerprint?, fallbackId: String): IdentityLabel {
        val ghost = GhostHandle.isGhostHandle(displayName)
        val name = displayName?.trim()?.takeIf { it.isNotEmpty() && !ghost }
        return when {
            name != null -> IdentityLabel(name, false, fingerprint?.short, ghost)
            fingerprint != null -> IdentityLabel(fingerprint.short, true, null, ghost)
            else -> IdentityLabel(deviceLabel(fallbackId), false, null, ghost)
        }
    }

    /** "Device 3F2A 91C0": a device-id prefix, explicitly not a key fingerprint. */
    fun deviceLabel(deviceId: String): String {
        val compact = deviceId.replace("-", "").uppercase().take(8)
        return "Device " + compact.chunked(4).joinToString(" ")
    }
}
