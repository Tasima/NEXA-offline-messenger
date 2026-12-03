// AccountPeerKeys - Keeps an account's trusted peer keys in step with the phone-wide key store.
package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.domain.util.PeerKeyRules
import com.asylo.nexa.data.DataLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The account-side half of trust (rules in `PeerKeyRules` / `HandshakeVisibilityRule`), kept out
 * of NearbyService (over the 400-line limit, needs Play services) so it runs on the JVM.
 * NearbyService applies the results to its catalog and `keyChangedPeers`.
 *
 * Every call runs on [ioDispatcher]: a key-store read can be an EncryptedSharedPreferences read
 * and decrypt, and callers such as VerifyPeerViewModel start on the main thread.
 */
internal class AccountPeerKeys(
    /** The key messages to [deviceId] are encrypted to (KeyManager, phone-wide). */
    private val deviceStoreKey: (deviceId: String) -> ByteArray?,
    /** This account's row; must not cache the owner as the active one (blueprint 6.4). */
    private val loadPeer: suspend (deviceId: String, ownerUserId: String) -> PeerProfile?,
    /** Visibility-only write (other fields kept); null when the row is gone. */
    private val writeVisibility: suspend (deviceId: String, ownerUserId: String, visibility: PeerVisibility) -> PeerProfile?,
    /** TRUSTED plus the pinned key in one write; null when the row is gone. */
    private val writeTrust: suspend (deviceId: String, ownerUserId: String, publicKey: ByteArray) -> PeerProfile?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    class Reconciled(
        /** The owner's rows as stored afterwards: rows that lost trust appear as written (OPEN). */
        val rows: List<PeerProfile>,
        /** Devices whose key changed for this account (TRUSTED, OPEN and BLOCKED alike). */
        val keyChanged: List<String>,
        /** Rows that lost trust, as stored afterwards. */
        val untrusted: List<PeerProfile>,
    )

    /**
     * When [ownerUserId]'s peers are loaded: every row of [rows] whose key differs from the store's
     * is a key change, and TRUSTED rows become OPEN. The store learns keys from handshakes made while
     * nobody is signed in (or whose row write failed); a handshake under another account replaces
     * the row instead (see `HandshakeVisibilityRule`). BLOCKED rows keep their visibility. A failed
     * key read or write only skips that row.
     */
    suspend fun reconcile(ownerUserId: String, rows: Collection<PeerProfile>): Reconciled = withContext(ioDispatcher) {
        val own = rows.filter { it.ownerUserId == ownerUserId }
        val mismatches = PeerKeyRules.reconcile(own, ::storeKeyOrNull)
        val untrusted = mismatches.filter { it.dropTrust }.mapNotNull { mismatch ->
            orNull("Failed to remove trust after a key change") {
                writeVisibility(mismatch.deviceId, ownerUserId, PeerVisibility.OPEN)
            }
        }
        val written = untrusted.associateBy { it.deviceId }
        Reconciled(own.map { written[it.deviceId] ?: it }, mismatches.map { it.deviceId }, untrusted)
    }

    /**
     * Trusts [deviceId] for the key whose fingerprint is [compared] and stores that key on the row.
     * Refused (null, nothing trusted) when the key shown for it is no longer [compared]. If the
     * store's key changes while saving (a handshake landed), the trust is withdrawn again.
     */
    suspend fun trust(deviceId: String, ownerUserId: String, compared: KeyFingerprint): PeerProfile? =
        withContext(ioDispatcher) {
            val row = loadPeer(deviceId, ownerUserId) ?: return@withContext null
            val storeBefore = deviceStoreKey(deviceId)
            val key = PeerKeyRules.keyToTrust(row.publicKey, storeBefore, compared) ?: return@withContext null
            val trusted = writeTrust(deviceId, ownerUserId, key) ?: return@withContext null
            if (!PeerKeyRules.sameKey(storeBefore, deviceStoreKey(deviceId))) {
                val fallback = if (row.visibility == PeerVisibility.BLOCKED) PeerVisibility.BLOCKED else PeerVisibility.OPEN
                // If this write fails too, the next handshake or sign-in still finds the key mismatch.
                orNull("Failed to withdraw trust after a key change") { writeVisibility(deviceId, ownerUserId, fallback) }
                return@withContext null
            }
            trusted
        }

    /** An unreadable key is treated as unknown: that row is left as it is (sends stay guarded). */
    private fun storeKeyOrNull(deviceId: String): ByteArray? = try {
        deviceStoreKey(deviceId)
    } catch (error: Exception) {
        DataLog.w(TAG, "Failed to read a peer key", error)
        null
    }

    private suspend fun <T> orNull(failure: String, block: suspend () -> T?): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        DataLog.w(TAG, failure, error)
        null
    }

    private companion object {
        const val TAG = "AccountPeerKeys"
    }
}
