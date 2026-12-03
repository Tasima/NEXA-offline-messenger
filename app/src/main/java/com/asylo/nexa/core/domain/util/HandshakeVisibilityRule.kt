// HandshakeVisibilityRule - Decides peer visibility and stored key when a handshake arrives.
package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerVisibility

/**
 * Two key records exist for every peer device, and they can disagree:
 * - the **device store** (`nexa_secure_keys`, KeyManager) is phone-wide: one key per device ID,
 *   updated by every handshake, even while nobody is signed in. Messages are encrypted to it.
 * - the **account key** is the `public_key` of the signed-in account's own `peers` row: the key
 *   this account last saw in a handshake, or the key it compared when trusting (trust is per account).
 *
 * Trust is decided against both, the account key first, so a key the store learnt without this
 * account's row being updated (a handshake while nobody was signed in, or whose row write failed)
 * never inherits its trust. A handshake under another account leaves no stale row behind: it
 * replaces this account's row outright (the gap below).
 *
 * Known gap (needs a schema change, not allowed): `peers` has `device_id` as its only primary key,
 * so a handshake under another account replaces this account's row for that device (owner, key
 * and visibility). The account's trust record for that device is then gone, not merely stale.
 */
object HandshakeVisibilityRule {

    class Decision(
        val visibility: PeerVisibility,
        /** What this account's row stores: the incoming key, else the account key it already had. */
        val keyToPersist: ByteArray?,
        /**
         * The incoming key differs from the account key or from the device-store key, or it is the
         * first key for a row trusted without one. Every trust reset is reported, so the trust UI
         * (`keyChangedPeers`) can explain it.
         */
        val keyChanged: Boolean,
    )

    /**
     * Whether the device store must revoke its cached secrets (`removePeerKey`) before storing
     * [incomingKey]. Tied to the store only, so it applies whether or not anyone is signed in.
     */
    fun revokesDeviceKey(deviceStoreKey: ByteArray?, incomingKey: ByteArray?): Boolean =
        PeerKeyRules.differs(incomingKey, deviceStoreKey)

    /**
     * @param existing this account's visibility for the device; null when it has no row.
     * @param accountKey the key on this account's row.
     * @param deviceStoreKey the device-store key as it was before this handshake stored [incomingKey].
     * @param incomingKey the key the handshake carried, if any.
     *
     * - New peer: OPEN.
     * - BLOCKED stays BLOCKED.
     * - A missing incoming key never erases the account's stored key.
     * - TRUSTED drops to OPEN when the incoming key differs from the account key or from the
     *   device-store key (for example: row trusted with K1, store already holding K2 from a handshake
     *   made while signed out, K2 arrives: K2 was never compared, so trust goes).
     * - TRUSTED drops to OPEN when a key appears for a row trusted without one: trust is only ever
     *   for the key that was compared, and no key was recorded for this account's trust. This is
     *   reported as a key change too, so the reset never happens silently.
     */
    fun decide(
        existing: PeerVisibility?,
        accountKey: ByteArray?,
        deviceStoreKey: ByteArray?,
        incomingKey: ByteArray?,
    ): Decision {
        val keyToPersist = incomingKey ?: accountKey
        val unrecordedTrust = existing == PeerVisibility.TRUSTED && accountKey == null && incomingKey != null
        val keyChanged = PeerKeyRules.differs(incomingKey, accountKey) ||
            PeerKeyRules.differs(incomingKey, deviceStoreKey) ||
            unrecordedTrust
        val visibility = when {
            existing == null -> PeerVisibility.OPEN
            existing == PeerVisibility.BLOCKED -> PeerVisibility.BLOCKED
            existing == PeerVisibility.TRUSTED && keyChanged -> PeerVisibility.OPEN
            else -> existing
        }
        return Decision(visibility, keyToPersist, keyChanged)
    }
}
