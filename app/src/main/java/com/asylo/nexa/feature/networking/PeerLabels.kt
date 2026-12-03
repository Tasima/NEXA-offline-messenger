// PeerLabels - Title / subtitle of a peer row from its name and key (blueprint 5 "Identity display").
package com.asylo.nexa.feature.networking

import androidx.compose.runtime.Immutable
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.util.GhostHandle
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText

/**
 * How a peer is named in a row. Keys are carried as fingerprint hex only (never the key bytes) so
 * the state stays comparable.
 *
 * @property subtitleIsFingerprint render [subtitle] in the monospace fingerprint style.
 * @property fingerprintHex the key the title or subtitle shows.
 * @property avatarKeyHex identicon seed only (`rememberIdenticonSeed`, core/ui): the fingerprint
 *   hex of the signed-in account's stored profile key, never a key only the transport reported, so
 *   the avatar matches every other screen. Null (no identicon) without a profile key. No default:
 *   every label states its avatar key, so a new call site can't drop to the neutral avatar silently.
 */
@Immutable
data class PeerLabelUi(
    val title: UiText,
    val titleIsFingerprint: Boolean,
    val subtitle: UiText?,
    val subtitleIsFingerprint: Boolean,
    val fingerprintHex: String?,
    val isGhost: Boolean,
    val avatarKeyHex: String?,
)

/** Pure identity rules shared by Nearby, Connectivity & power and the relay queue. */
object PeerLabels {

    /**
     * - Named peer: title = name, subtitle = short fingerprint (or "No key yet").
     * - Ghost peer (or no usable name) with a key: title = short fingerprint, subtitle "Ghost".
     * - Nothing known: "Device 3F2A 91C0" (a device-ID prefix, explicitly not a fingerprint).
     *
     * @param publicKey the key to name the peer by (may be one only the transport reported).
     * @param profileKey the account's stored profile key: the identicon seed, whatever [publicKey] is.
     */
    fun of(deviceId: String, displayName: String?, publicKey: ByteArray?, profileKey: ByteArray?): PeerLabelUi {
        val fingerprint = KeyFingerprint.ofOrNull(publicKey)
        val avatar = KeyFingerprint.ofOrNull(profileKey)?.hex
        val ghost = GhostHandle.isGhostHandle(displayName)
        val name = displayName?.trim()?.takeIf { it.isNotEmpty() && !ghost }
        val ghostSubtitle = if (ghost) UiText.Res(R.string.nearby_peer_ghost) else null
        return when {
            name != null && fingerprint != null ->
                PeerLabelUi(UiText.Raw(name), false, UiText.Raw(fingerprint.short), true, fingerprint.hex, false, avatar)
            name != null ->
                PeerLabelUi(UiText.Raw(name), false, UiText.Res(R.string.nearby_peer_no_key), false, null, false, avatar)
            fingerprint != null ->
                PeerLabelUi(UiText.Raw(fingerprint.short), true, ghostSubtitle, false, fingerprint.hex, ghost, avatar)
            else ->
                PeerLabelUi(
                    title = UiText.Res(R.string.nearby_peer_device, deviceLabel(deviceId)),
                    titleIsFingerprint = false,
                    subtitle = ghostSubtitle ?: UiText.Res(R.string.nearby_peer_no_key),
                    subtitleIsFingerprint = false,
                    fingerprintHex = null,
                    isGhost = ghost,
                    avatarKeyHex = avatar,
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
            avatarKeyHex = null,
        )
    }

    /** "3F2A 91C0": the first 8 hex digits of the device ID, grouped. */
    fun deviceLabel(deviceId: String): String =
        deviceId.replace("-", "").uppercase().take(DEVICE_PREFIX).chunked(KeyFingerprint.GROUP).joinToString(" ")

    private const val DEVICE_PREFIX = 8
}
