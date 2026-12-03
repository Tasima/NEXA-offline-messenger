// PeerKeyRules - Pure checks between an account's trusted peer key and the phone-wide key store.
package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility

/**
 * The account key (its `peers` row) and the device-store key are described in
 * [HandshakeVisibilityRule]. These rules keep trust tied to the key the account compared.
 */
object PeerKeyRules {

    /** Both keys are known and they are different keys. */
    fun differs(a: ByteArray?, b: ByteArray?): Boolean = a != null && b != null && !a.contentEquals(b)

    /** Both absent, or both present with the same bytes. */
    fun sameKey(a: ByteArray?, b: ByteArray?): Boolean =
        if (a == null || b == null) a == null && b == null else a.contentEquals(b)

    /**
     * Trusted-only sends: the key messages are encrypted to ([deviceStoreKey]) must be the key the
     * account trusted ([accountKey]). A missing key on either side is not a match.
     */
    fun isTrustedKeyCurrent(accountKey: ByteArray?, deviceStoreKey: ByteArray?): Boolean =
        accountKey != null && deviceStoreKey != null && accountKey.contentEquals(deviceStoreKey)

    /**
     * The key to pin when the person confirms that [compared] matches: the key the trust screens
     * show (device store first, else the account key), but only while it still has that fingerprint.
     * Null means the key moved since it was compared (or there is none), so nothing may be trusted.
     */
    fun keyToTrust(accountKey: ByteArray?, deviceStoreKey: ByteArray?, compared: KeyFingerprint): ByteArray? {
        val shown = deviceStoreKey ?: accountKey
        return shown.takeIf { KeyFingerprint.ofOrNull(it) == compared }
    }

    /** A row of the account becoming active whose key is no longer the device-store key. */
    data class KeyMismatch(
        val deviceId: String,
        /** TRUSTED rows lose trust (OPEN); OPEN and BLOCKED rows keep their visibility. */
        val dropTrust: Boolean,
    )

    /**
     * Sign-in reconciliation. The store may have learnt a new key while the account was signed
     * out; every row whose key differs from it (both known) is a key change for that account.
     * BLOCKED rows are reported but their visibility is never touched.
     */
    fun reconcile(rows: Collection<PeerProfile>, deviceStoreKey: (deviceId: String) -> ByteArray?): List<KeyMismatch> =
        rows.mapNotNull { row ->
            if (!differs(row.publicKey, deviceStoreKey(row.deviceId))) return@mapNotNull null
            KeyMismatch(row.deviceId, dropTrust = row.visibility == PeerVisibility.TRUSTED)
        }
}
