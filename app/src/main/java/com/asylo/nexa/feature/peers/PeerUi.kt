// PeerUi - UI models and pure mappers shared by PeerDetail and VerifyPeer.
package com.asylo.nexa.feature.peers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.GhostHandle
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText

/**
 * How a peer is titled (blueprint 5, identity display): the display name, else the Short
 * fingerprint (Ghost or unnamed peers), else a device-ID prefix that is explicitly not a key.
 */
@Immutable
sealed interface PeerTitleUi {
    data class Name(val name: String) : PeerTitleUi
    data class Fingerprint(val shortFingerprint: String) : PeerTitleUi
    data class Device(val idPrefix: String) : PeerTitleUi

    fun asUiText(): UiText = when (this) {
        is Name -> UiText.Raw(name)
        is Fingerprint -> UiText.Raw(shortFingerprint)
        is Device -> UiText.Res(R.string.peer_detail_device_label, idPrefix)
    }
}

/** Resolved title text for display. */
@Composable
fun PeerTitleUi.text(): String = asUiText().asString()

/**
 * What TalkBack should say for a title that is hex (a fingerprint or a device-ID prefix): one
 * character at a time, group by group, instead of words or numbers. Null for a name.
 */
@Composable
fun PeerTitleUi.spokenOrNull(): String? = when (this) {
    is PeerTitleUi.Name -> null
    is PeerTitleUi.Fingerprint ->
        stringResource(R.string.identity_fingerprint_spoken, fingerprintSpoken(hexGroups(shortFingerprint)))
    is PeerTitleUi.Device -> stringResource(R.string.peer_detail_device_label, fingerprintSpoken(hexGroups(idPrefix)))
}

private fun hexGroups(grouped: String): List<String> =
    grouped.filter { !it.isWhitespace() }.chunked(KeyFingerprint.GROUP)

/** Same rules as `IdentityDisplay.labelFor`, with the device fallback taken from resources. */
fun peerTitleOf(displayName: String?, fingerprint: KeyFingerprint?, deviceId: String): PeerTitleUi {
    val name = displayName?.trim()?.takeIf { it.isNotEmpty() && !GhostHandle.isGhostHandle(it) }
    return when {
        name != null -> PeerTitleUi.Name(name)
        fingerprint != null -> PeerTitleUi.Fingerprint(fingerprint.short)
        else -> PeerTitleUi.Device(deviceIdPrefix(deviceId))
    }
}

/** "3F2A 91C0": the first 8 hex characters of a device ID, grouped like a fingerprint. */
fun deviceIdPrefix(deviceId: String): String =
    deviceId.replace("-", "").uppercase().take(DEVICE_PREFIX_CHARS).chunked(KeyFingerprint.GROUP).joinToString(" ")

private const val DEVICE_PREFIX_CHARS = 8

fun PeerVisibility.toTrustLevel(): TrustLevel = when (this) {
    PeerVisibility.TRUSTED -> TrustLevel.Trusted
    PeerVisibility.BLOCKED -> TrustLevel.Blocked
    PeerVisibility.OPEN -> TrustLevel.Unverified
}

fun KeyFingerprint.toUi(): FingerprintUi = FingerprintUi(hex)

/**
 * Identicon seed derived from the fingerprint bytes, so UI state never carries a key ByteArray.
 * A recognition aid only; verification always compares codes.
 *
 * TODO(P5-merge): Chats, Chat and Nearby must seed PeerAvatar the same way (fingerprint bytes,
 *  i.e. SHA-256 of the public key) or the same peer shows different identicons per screen.
 */
fun FingerprintUi.identiconSeed(): ByteArray =
    hex.chunked(2).mapNotNull { it.toIntOrNull(HEX_RADIX)?.toByte() }.toByteArray()

private const val HEX_RADIX = 16
