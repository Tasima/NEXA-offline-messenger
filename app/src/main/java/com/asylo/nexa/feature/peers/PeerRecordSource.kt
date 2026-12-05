// PeerRecordSource - Live peer profile plus the key NEXA encrypts to, as plain values.
package com.asylo.nexa.feature.peers

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * One peer as the trust screens need it. No ByteArray leaves [PeerRecordSource].
 *
 * @property fingerprint the key messages are encrypted to (key store first): shown and compared.
 * @property avatarKeyHex the fingerprint hex of the account's stored profile key: identicon seed
 *   only, so the avatar matches every other screen. Null when the profile has no key.
 */
data class PeerRecord(
    val deviceId: String,
    val displayName: String?,
    val visibility: PeerVisibility,
    val fingerprint: KeyFingerprint?,
    val avatarKeyHex: String?,
    val lastSeenAt: Long?,
    val keysExchangedAt: Long?,
)

/**
 * Reads [peerId] from the active owner's in-memory catalog (`peerContacts`), falling back to the
 * database once when the catalog doesn't hold it. The fingerprint comes from the key the
 * messaging layer encrypts to (`IdentityRepository.getPeerPublicKey`), else the stored profile key;
 * the avatar seed always comes from the stored profile key.
 */
class PeerRecordSource(
    private val peerId: String,
    private val networking: NetworkingRepository,
    private val peers: PeerRepository,
    private val identity: IdentityRepository,
    private val session: SessionRepository,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val reloads = MutableStateFlow(0)

    /** Null when the signed-in account has no profile for this device. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val record: Flow<PeerRecord?> = combine(
        networking.peerContacts.map { it[peerId] }.distinctUntilChanged(),
        reloads,
    ) { contact, _ -> contact }
        .mapLatest { contact -> withContext(ioDispatcher) { load(contact) } }

    /** Re-reads the key and profile (for example after the key changed under an open screen). */
    fun reload() {
        reloads.update { it + 1 }
    }

    /**
     * The fingerprint of the key right now, read fresh (checked again just before trusting). Same
     * sources and order as [record], so an unchanged key always compares equal.
     */
    suspend fun currentFingerprint(): KeyFingerprint? = withContext(ioDispatcher) {
        val profile = networking.peerContacts.value[peerId] ?: loadFromDatabase()
        KeyFingerprint.ofOrNull(peerKey(profile))
    }

    private suspend fun load(contact: PeerProfile?): PeerRecord? {
        val profile = contact ?: loadFromDatabase() ?: return null
        return PeerRecord(
            deviceId = peerId,
            displayName = profile.displayName,
            visibility = profile.visibility,
            fingerprint = KeyFingerprint.ofOrNull(peerKey(profile)),
            avatarKeyHex = KeyFingerprint.ofOrNull(profile.publicKey)?.hex,
            lastSeenAt = profile.lastSeen.takeIf { it > 0L },
            keysExchangedAt = profile.handshakeTimestamp
                ?: runCatching { identity.getHandshakeTimestamp(peerId) }.getOrNull(),
        )
    }

    private suspend fun loadFromDatabase(): PeerProfile? {
        val owner = session.activeUserId.value ?: return null
        return runCatching { peers.getPeerProfile(peerId, owner) }.getOrNull()
    }

    private fun peerKey(profile: PeerProfile?): ByteArray? =
        runCatching { identity.getPeerPublicKey(peerId) }.getOrNull() ?: profile?.publicKey
}
