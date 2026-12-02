// ScanResult - What the Scanner hands back to VerifyPeer (Verify purpose only).
package com.asylo.nexa.core.navigation

import kotlinx.serialization.Serializable

/**
 * A device ID read from a NEXA QR code. It only proves which device the code belongs to, never the
 * peer's key fingerprint.
 *
 * @property verifyPeerId the peer being verified when the scan started (routes the result back).
 * @property deviceId the device ID that was scanned.
 */
@Serializable
data class ScanResult(val verifyPeerId: String, val deviceId: String) {
    /** Whether the scanned code belongs to the peer being verified. */
    val matches: Boolean get() = deviceId.equals(verifyPeerId, ignoreCase = true)
}
