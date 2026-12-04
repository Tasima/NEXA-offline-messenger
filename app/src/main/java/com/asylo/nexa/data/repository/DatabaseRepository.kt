// DatabaseRepository - Provides data access operations across Room DAOs.
// Created by Thanyani Nemukumbini.
// Date: 2025-08-18
package com.asylo.nexa.data.repository

import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.util.HandshakeVisibilityRule
import com.asylo.nexa.data.local.AppDatabase
import com.asylo.nexa.data.local.getLatestMessagePerPeer
import com.asylo.nexa.data.local.getOutgoingMessageTimes
import com.asylo.nexa.data.local.mergePeer
import com.asylo.nexa.data.local.resetLegacyTrust
import com.asylo.nexa.data.local.trustPeerKey
import com.asylo.nexa.data.local.updatePeerVisibility
import com.asylo.nexa.data.local.entity.PendingBundleEntity
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import org.json.JSONObject

class DatabaseRepository(context: Context) : AccountRepository, PeerRepository, MessageRepository {

    private val database = AppDatabase.getDatabase(context)

    private val peerWriteFeed = PeerWriteFeed()

    /**
     * Every peer row written through this repository (upsert, trust, visibility), so the Nearby peer
     * catalog also follows writes made elsewhere, such as Find device's "Save & message anyway".
     */
    val peerWrites: SharedFlow<PeerWrite> get() = peerWriteFeed.flow

    @Volatile
    private var activeOwnerUserId: String? = null

    // setActiveOwnerUserId: caches the trimmed owner id so lookups reuse latest session.
    override fun setActiveOwnerUserId(userId: String?) {
        activeOwnerUserId = userId?.trim()?.takeIf { it.isNotEmpty() }
    }

    // getActiveOwnerUserId: returns cached owner or falls back to current user from DB.
    override suspend fun getActiveOwnerUserId(): String? = withContext(Dispatchers.IO) {
        activeOwnerUserId ?: database.getCurrentUser()?.id?.also { activeOwnerUserId = it }
    }

    /**
     * Trims the owner id and ensures it is non-blank. It no longer caches the id as the active
     * owner: only sign-in, restore and sign-out set that (setActiveOwnerUserId, registerUser,
     * authenticateUser, restoreRememberedUser, logoutCurrentUser). A message save, a history read
     * or a peer read still in flight during sign-out (a send in the app scope, a handshake, a
     * catalog reload) would otherwise make the outgoing account active again, and NearbyService
     * falls back to the cached owner while signed out.
     */
    private fun normalizeOwnerId(ownerUserId: String): String = requireOwner(ownerUserId)

    // registerUser: validates uniqueness, hashes password, stores user, and marks them current.
    override suspend fun registerUser(
        // Thanyani: validation stays lightweight here—Room enforces uniqueness via DAO.
        username: String,
        rawPassword: String,
        deviceInfo: String?
    ): RegistrationResult = withContext(Dispatchers.IO) {
        val normalizedUsername = username.trim()

        if (normalizedUsername.isEmpty()) {
            return@withContext RegistrationResult.InvalidInput
        }

        if (database.findUserByUsername(normalizedUsername) != null) {
            return@withContext RegistrationResult.UsernameTaken
        }

        val hashedPassword = hashPassword(rawPassword)
        // Thanyani: compare hashed value to avoid leaking plaintext into logs.
        // Thanyani: SHA-256 keeps client-side auth deterministic; server would salt if expanded.
        val user = UserEntity(
            // Siyabonga: UI expects username mirrored back so mark as current immediately.
            username = normalizedUsername,
            email = "",
            passwordHash = hashedPassword,
            deviceInfo = deviceInfo,
            isCurrentUser = true
        )

        val inserted = database.insertUser(user)
        if (!inserted) {
            // Thanyani: bail gracefully if insert fails—Room likely rejected duplicate id.
            return@withContext RegistrationResult.Failure
        }

        database.markCurrentUser(user.id)
        // Thanyani: mark before emitting success so session manager sees consistent state.
        activeOwnerUserId = user.id
        RegistrationResult.Success(user)
    }
    // authenticateUser: verifies credentials, stamps last seen, and marks account current.
    override suspend fun authenticateUser(
        username: String,
        rawPassword: String
    ): AuthenticationResult = withContext(Dispatchers.IO) {
        val user = database.findUserByUsername(username.trim())
            // Thanyani: username is normalized earlier so we skip extra formatting here.
            ?: return@withContext AuthenticationResult.UserNotFound

        val hashedPassword = hashPassword(rawPassword)
        // Thanyani: compare hashed value to avoid leaking plaintext into logs.
        // Thanyani: SHA-256 keeps client-side auth deterministic; server would salt if expanded.
        if (user.passwordHash != hashedPassword) {
            return@withContext AuthenticationResult.InvalidCredentials
        }

        val updated = user.copy(
            lastSeen = System.currentTimeMillis(),
            isCurrentUser = true
        )
        database.markCurrentUser(user.id)
        // Thanyani: mark before emitting success so session manager sees consistent state.
        database.updateLastSeen(user.id, updated.lastSeen)
        activeOwnerUserId = updated.id
        AuthenticationResult.Success(updated)
    }

    // upsertPeerProfile: merges peer attributes from discovery and persists them for owner.
    override suspend fun upsertPeerProfile(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        lastSeen: Long,
        visibility: PeerVisibility,
        publicKey: ByteArray?,
        handshakeTimestamp: Long?,
        serviceId: String?,
        identityHash: String?,
        ownerUserId: String,
        lastRelayAttempt: Long?
    ) = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        val resolvedInteraction = handshakeTimestamp?.let { maxOf(lastSeen, it) } ?: lastSeen
        val resolvedRelay = lastRelayAttempt ?: 0L
        val fingerprint = identityHash ?: when {
            publicKey != null || !serviceId.isNullOrBlank() || !displayName.isNullOrBlank() ->
                PeerProfile.computeIdentityFingerprint(displayName, serviceId, publicKey)
            else -> null
        }

        database.upsertPeer(
            deviceId = deviceId,
            displayName = displayName,
            lastEndpoint = lastEndpointId,
            lastSeen = lastSeen,
            visibility = visibility,
            handshakeTimestamp = handshakeTimestamp,
            publicKey = publicKey,
            serviceId = serviceId,
            identityHash = fingerprint,
            ownerUserId = resolvedOwnerId,
            lastInteraction = resolvedInteraction,
            lastRelayAttempt = resolvedRelay
        )
        peerWriteFeed.publish(deviceId, resolvedOwnerId)
    }

    // markPeerTrusted: flips visibility and relay metadata so peer becomes trusted.
    override suspend fun markPeerTrusted(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        publicKey: ByteArray?,
        serviceId: String?,
        ownerUserId: String
    ): PeerProfile = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        val fingerprint = PeerProfile.computeIdentityFingerprint(displayName, serviceId, publicKey)

        database.upsertPeer(
            deviceId = deviceId,
            displayName = displayName,
            lastEndpoint = lastEndpointId,
            lastSeen = timestamp,
            visibility = PeerVisibility.TRUSTED,
            handshakeTimestamp = timestamp,
            publicKey = publicKey,
            serviceId = serviceId,
            identityHash = fingerprint,
            ownerUserId = resolvedOwnerId,
            lastInteraction = timestamp,
            lastRelayAttempt = 0L
        )
        peerWriteFeed.publish(deviceId, resolvedOwnerId)

        database.getPeer(deviceId, resolvedOwnerId) ?: PeerProfile(
            deviceId = deviceId,
            displayName = displayName,
            lastEndpointId = lastEndpointId,
            lastSeen = timestamp,
            visibility = PeerVisibility.TRUSTED,
            handshakeTimestamp = timestamp,
            publicKey = publicKey,
            serviceId = serviceId,
            identityHash = fingerprint,
            ownerUserId = resolvedOwnerId,
            lastInteraction = timestamp,
            lastRelayAttempt = 0L
        )
    }

    // saveMessage: writes message to store, pruning oldest when thresholds exceed.
    override suspend fun saveMessage(message: StoredMessageEntity, ownerUserId: String): Boolean = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        val scopedMessage = if (resolvedOwnerId == message.ownerUserId.trim()) {
            message
        } else {
            message.copy(ownerUserId = resolvedOwnerId)
        }
        database.insertMessage(scopedMessage)
    }

    // getConversationMessages: delegates to DB helper to gather history between devices.
    override suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int?
    ): List<StoredMessageEntity> = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.getConversationMessages(localDeviceId, peerDeviceId, resolvedOwnerId, limit)
    }

    // getPeerProfile: fetches single peer profile for UI or routing decisions.
    override suspend fun getPeerProfile(deviceId: String, ownerUserId: String): PeerProfile? = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.getPeer(deviceId, resolvedOwnerId)
    }

    // getPeerProfiles: loads all peer records tied to owner for overview screens.
    override suspend fun getPeerProfiles(ownerUserId: String): List<PeerProfile> = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.getPeers(resolvedOwnerId)
    }

    // getTrustedPeers: filters peer list to only trusted entries for secure messaging flows.
    override suspend fun getTrustedPeers(ownerUserId: String): List<PeerProfile> = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.getPeers(resolvedOwnerId).filter { it.visibility == PeerVisibility.TRUSTED }
    }

    // cleanupOldPeers: trims peer table using database helper when exceeding cap.
    override suspend fun cleanupOldPeers(ownerUserId: String, maxCount: Int) = withContext(Dispatchers.IO) {
        if (maxCount <= 0) {
            return@withContext
        }
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.prunePeersForOwner(resolvedOwnerId, maxCount)
    }

    // cleanupConversationCache: prunes stored messages for owner/local device pair.
    override suspend fun cleanupConversationCache(ownerUserId: String, localDeviceId: String) = withContext(Dispatchers.IO) {
        val resolvedOwnerId = normalizeOwnerId(ownerUserId)
        // Thanyani: stash normalized owner for downstream queries (Room expects trimmed values).
        database.pruneMessagesForOwner(resolvedOwnerId, localDeviceId)
    }

    // --- Redesign additions: these never write the owner cache (see requireOwner). ---

    override suspend fun isUsernameAvailable(username: String, excludeUserId: String?): Boolean =
        withContext(Dispatchers.IO) {
            val existing = database.findUserByUsername(username.trim()) ?: return@withContext true
            excludeUserId != null && existing.id == excludeUserId
        }

    override suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String): List<StoredMessageEntity> =
        withContext(Dispatchers.IO) { database.getLatestMessagePerPeer(requireOwner(ownerUserId), localDeviceId) }

    override suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long): Map<String, Long> =
        withContext(Dispatchers.IO) { database.getOutgoingMessageTimes(requireOwner(ownerUserId), localDeviceId, sinceMillis) }

    /**
     * The account's peer row, never caching [ownerUserId] as the active owner: a read still in
     * flight during sign-out must not make the outgoing account active again. (getPeerProfile now
     * behaves the same; this is the name the trust and messaging wiring tests pin.)
     */
    suspend fun findPeerProfile(deviceId: String, ownerUserId: String): PeerProfile? =
        withContext(Dispatchers.IO) { database.getPeer(deviceId, requireOwner(ownerUserId)) }

    /** Sets only the visibility of [deviceId]; every other stored field is preserved. */
    suspend fun updatePeerVisibility(deviceId: String, ownerUserId: String, visibility: PeerVisibility): PeerProfile? =
        withContext(Dispatchers.IO) {
            val owner = requireOwner(ownerUserId)
            database.updatePeerVisibility(deviceId, owner, visibility)?.also { peerWriteFeed.publish(deviceId, owner) }
        }

    /**
     * Sets [deviceId] TRUSTED and stores [publicKey] (the key that was compared) on the same row in
     * one write; identity_hash follows the key. Callers check the key is still current first.
     */
    suspend fun trustPeerKey(deviceId: String, ownerUserId: String, publicKey: ByteArray): PeerProfile? =
        withContext(Dispatchers.IO) {
            val owner = requireOwner(ownerUserId)
            database.trustPeerKey(deviceId, owner, publicKey)?.also { peerWriteFeed.publish(deviceId, owner) }
        }

    /** What [recordHandshake] decided, and the row as read back once its write committed. */
    class HandshakeRecord(val decision: HandshakeVisibilityRule.Decision, val peer: PeerProfile?)

    /**
     * Stores a handshake for [ownerUserId]: reads the account's row, lets [decide] choose the
     * visibility and key from it, and writes the merged row, all in one write transaction
     * ([mergePeer]). A Block, Remove trust or trust saved meanwhile ([updatePeerVisibility],
     * [trustPeerKey]) is therefore never overwritten by a decision made from the row before it.
     * The row is written as the handshake's [upsertPeerProfile] call wrote it: identity hash from
     * the name, service id and the key kept; relay attempt kept; seen, handshake and interaction
     * times all [seenAt]. [decide] runs inside the transaction (pure, no I/O). Doesn't cache the owner.
     */
    suspend fun recordHandshake(
        deviceId: String,
        ownerUserId: String,
        displayName: String?,
        lastEndpointId: String?,
        serviceId: String?,
        seenAt: Long,
        decide: (existing: PeerProfile?) -> HandshakeVisibilityRule.Decision,
    ): HandshakeRecord = withContext(Dispatchers.IO) {
        val owner = requireOwner(ownerUserId)
        var decision: HandshakeVisibilityRule.Decision? = null
        val stored = database.mergePeer(deviceId, owner) { existing ->
            val made = decide(existing).also { decision = it }
            PeerProfile(
                deviceId = deviceId,
                displayName = displayName,
                lastEndpointId = lastEndpointId,
                lastSeen = seenAt,
                visibility = made.visibility,
                handshakeTimestamp = seenAt,
                publicKey = made.keyToPersist,
                serviceId = serviceId,
                identityHash = PeerProfile.computeIdentityFingerprint(displayName, serviceId, made.keyToPersist),
                ownerUserId = owner,
                lastInteraction = seenAt,
                lastRelayAttempt = existing?.lastRelayAttempt ?: 0L,
            )
        }
        peerWriteFeed.publish(deviceId, owner)
        HandshakeRecord(checkNotNull(decision), stored)
    }

    /** One-time data fix: legacy TRUSTED rows were never verified, so they become OPEN. */
    suspend fun resetLegacyTrust(): Int = withContext(Dispatchers.IO) { database.resetLegacyTrust() }

    // requireOwner: like normalizeOwnerId, but without caching the id as the active owner.
    private fun requireOwner(ownerUserId: String): String =
        ownerUserId.trim().also { require(it.isNotEmpty()) { "ownerUserId must not be blank" } }

    // getCurrentUser: retrieves currently marked user for session handoff.
    override suspend fun getCurrentUser(): UserEntity? = withContext(Dispatchers.IO) {
        database.getCurrentUser()
    }

    // restoreRememberedUser: re-activates remembered account when auto-login kicks in.
    override suspend fun restoreRememberedUser(userId: String): UserEntity? = withContext(Dispatchers.IO) {
        val user = database.findUserById(userId) ?: return@withContext null
        val refreshed = user.copy(
            lastSeen = System.currentTimeMillis(),
            isCurrentUser = true
        )
        database.markCurrentUser(user.id)
        // Thanyani: mark before emitting success so session manager sees consistent state.
        database.updateLastSeen(user.id, refreshed.lastSeen)
        activeOwnerUserId = refreshed.id
        refreshed
    }

    // logoutCurrentUser: clears active flag and cached owner to fully sign out.
    override suspend fun logoutCurrentUser() = withContext(Dispatchers.IO) {
        database.clearCurrentUser()
        activeOwnerUserId = null
    }

    // updateCurrentUserProfile: applies profile edits to active user row and returns updated entity.
    override suspend fun updateCurrentUserProfile(
        username: String,
        firstName: String?,
        lastName: String?,
        profilePicture: ByteArray?
    ): ProfileUpdateResult = withContext(Dispatchers.IO) {
        val current = database.getCurrentUser() ?: return@withContext ProfileUpdateResult.NotLoggedIn

        val normalizedUsername = username.trim()
        if (normalizedUsername.isEmpty()) {
            return@withContext ProfileUpdateResult.InvalidInput
        }

        database.findUserByUsername(normalizedUsername)?.let { existing ->
            if (existing.id != current.id) {
                return@withContext ProfileUpdateResult.UsernameTaken
            }
        }

        val updated = current.copy(
            username = normalizedUsername,
            profilePicture = profilePicture ?: current.profilePicture,
            deviceInfo = buildDeviceInfoPayload(firstName, lastName)
        )

        if (database.updateUser(updated)) {
            ProfileUpdateResult.Success(updated)
        } else {
            ProfileUpdateResult.Failure
        }
    }

    // changeCurrentUserPassword: verifies old password then stores new hash in place.
    override suspend fun changeCurrentUserPassword(
        currentPassword: String,
        newPassword: String
    ): PasswordChangeResult = withContext(Dispatchers.IO) {
        val current = database.getCurrentUser() ?: return@withContext PasswordChangeResult.NotLoggedIn

        if (newPassword.length < 6) {
            return@withContext PasswordChangeResult.TooShort
        }

        val currentHash = hashPassword(currentPassword)
        if (current.passwordHash != currentHash) {
            return@withContext PasswordChangeResult.IncorrectPassword
        }

        val updated = current.copy(
            passwordHash = hashPassword(newPassword),
            lastSeen = System.currentTimeMillis(),
            isCurrentUser = true
        )

        if (database.updateUser(updated)) {
            PasswordChangeResult.Success
        } else {
            PasswordChangeResult.Failure
        }
    }

    // savePendingBundle: writes DTN pending entry using database helper.
    suspend fun savePendingBundle(entity: PendingBundleEntity) = withContext(Dispatchers.IO) {
        database.upsertPendingBundle(entity)
    }

    // removePendingBundle: deletes DTN pending record once fulfilled.
    suspend fun removePendingBundle(bundleId: String) = withContext(Dispatchers.IO) {
        database.deletePendingBundle(bundleId)
    }

    // loadPendingBundles: fetches all pending bundles awaiting delivery.
    suspend fun loadPendingBundles(): List<PendingBundleEntity> = withContext(Dispatchers.IO) {
        database.getPendingBundles()
    }

    // updatePendingBundleAttempt: stores retry metadata after each attempt.
    suspend fun updatePendingBundleAttempt(
        bundleId: String,
        attemptedPeers: Set<String>,
        lastAttemptAt: Long,
        hopCount: Int
    ) = withContext(Dispatchers.IO) {
        val csv = attemptedPeers.joinToString(separator = ",")
        database.updatePendingBundleAttempt(bundleId, csv, lastAttemptAt, hopCount)
    }

    // pruneExpiredPendingBundles: removes stale pending entries and returns count.
    suspend fun pruneExpiredPendingBundles(now: Long): Int = withContext(Dispatchers.IO) {
        database.cleanupExpiredPendingBundles(now)
    }

    // buildDeviceInfoPayload: constructs small JSON payload for profile display names.
    private fun buildDeviceInfoPayload(firstName: String?, lastName: String?): String? {
        val json = JSONObject()
        if (!firstName.isNullOrBlank()) {
            json.put("firstName", firstName.trim())
        }
        if (!lastName.isNullOrBlank()) {
            json.put("lastName", lastName.trim())
        }
        return if (json.length() == 0) null else json.toString()
    }

    // hashPassword: runs SHA-256 over password and returns lowercase hex digest.
    private fun hashPassword(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(password.toByteArray(Charsets.UTF_8))
        return hash.joinToString(separator = "") { byte ->
            ((byte.toInt() and 0xFF) + 0x100).toString(16).substring(1)
        }
    }
}

















