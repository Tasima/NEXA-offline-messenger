// PeerLabels - Title / subtitle of a peer row from its name and key (blueprint 5 "Identity display").
package com.asylo.nexa.feature.networking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.util.GhostHandle
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText

/**
 * How a peer is named in a row. The fingerprint is carried as hex only (never the key bytes) so
 * the state stays comparable; [identiconSeed] turns it back into avatar bits in the UI.
 *
 * @property subtitleIsFingerprint render [subtitle] in the monospace fingerprint style.
 */
@Immutable
data class PeerLabelUi(
    val title: UiText,
    val titleIsFingerprint: Boolean,
    val subtitle: UiText?,
    val subtitleIsFingerprint: Boolean,
    val fingerprintHex: String?,
    val isGhost: Boolean,
)

/** Pure identity rules shared by Nearby, Connectivity & power and the relay queue. */
object PeerLabels {

    /**
     * - Named peer: title = name, subtitle = short fingerprint (or "No key yet").
     * - Ghost peer (or no usable name) with a key: title = short fingerprint, subtitle "Ghost".
     * - Nothing known: "Device 3F2A 91C0" (a device-ID prefix, explicitly not a fingerprint).
     */
    fun of(deviceId: String, displayName: String?, publicKey: ByteArray?): PeerLabelUi {
        val fingerprint = KeyFingerprint.ofOrNull(publicKey)
        val ghost = GhostHandle.isGhostHandle(displayName)
        val name = displayName?.trim()?.takeIf { it.isNotEmpty() && !ghost }
        val ghostSubtitle = if (ghost) UiText.Res(R.string.nearby_peer_ghost) else null
        return when {
            name != null && fingerprint != null ->
                PeerLabelUi(UiText.Raw(name), false, UiText.Raw(fingerprint.short), true, fingerprint.hex, false)
            name != null ->
                PeerLabelUi(UiText.Raw(name), false, UiText.Res(R.string.nearby_peer_no_key), false, null, false)
            fingerprint != null ->
                PeerLabelUi(UiText.Raw(fingerprint.short), true, ghostSubtitle, false, fingerprint.hex, ghost)
            else ->
                PeerLabelUi(
                    title = UiText.Res(R.string.nearby_peer_device, deviceLabel(deviceId)),
                    titleIsFingerprint = false,
                    subtitle = ghostSubtitle ?: UiText.Res(R.string.nearby_peer_no_key),
                    subtitleIsFingerprint = false,
                    fingerprintHex = null,
                    isGhost = ghost,
                )
        }
    }

    /** A transport endpoint that has not identified itself yet: its advertised name is self-declared. */
    fun unidentified(endpointName: String?): PeerLabelUi {
        val name = endpointName?.trim()?.takeIf { it.isNotEmpty() }
        return PeerLabelUi(
            title = name?.let { UiText.Raw(it) } ?: UiText.Res(R.string.nearby_peer_unknown_name),
            titleIsFingerprint = false,
            subtitle = UiText.Res(R.string.nearby_peer_self_declared),
            subtitleIsFingerprint = false,
            fingerprintHex = null,
            isGhost = false,
        )
    }

    /** "3F2A 91C0": the first 8 hex digits of the device ID, grouped. */
    fun deviceLabel(deviceId: String): String =
        deviceId.replace("-", "").uppercase().take(DEVICE_PREFIX).chunked(KeyFingerprint.GROUP).joinToString(" ")

    private const val DEVICE_PREFIX = 8
}

/** Identicon bits for an avatar, decoded from the fingerprint hex (null when there is no key). */
@Composable
fun identiconSeed(fingerprintHex: String?): ByteArray? = remember(fingerprintHex) {
    fingerprintHex?.let(::hexToBytes)
}

internal fun hexToBytes(hex: String): ByteArray? {
    if (hex.isEmpty() || hex.length % 2 != 0) return null
    return runCatching { ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() } }
        .getOrNull()
}
