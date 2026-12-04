// MessagingEngine - MessagingRepository over the single EnhancedMsgHandler, DTN and the message store.
package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.MessageEntity
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.util.PeerKeyRules
import com.asylo.nexa.data.DataLog
import com.asylo.nexa.data.network.dtn.DTNConfig
import com.asylo.nexa.data.network.dtn.DTNMessageState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns messaging for whoever is signed in.
 *
 * - One [OwnerMessageCenter] per active owner, created from [centerFactory] and detached from the
 *   shared handler when the owner changes or signs out. Incoming messages while signed out are
 *   dropped (there is no centre to persist them).
 * - Outgoing messages are stored under the DTN bundle id, so both devices use the same id.
 * - [relayQueue] is owner-scoped: DTN sees one device ID for every account on the phone, so a
 *   bundle is the active owner's only when its id is a message that owner sent (see [OwnBundles]).
 * - Sends run in [appScope], so leaving a screen never cancels a half-finished send.
 * - Trusted-only sends need the key the account trusted ([peerRecord]'s public key) to be the key
 *   the handler encrypts to ([peerDeviceKey], phone-wide): the store may hold a key this account
 *   never compared (learnt while signed out), and trust never carries over to it. The key checked
 *   here is handed to [OutboundTransport.sendSigned], which encrypts to exactly that key and sends
 *   nothing when the store no longer holds it, so a handshake landing between the check and the
 *   encryption can't swap the key a message is encrypted to (reported as not trusted).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MessagingEngine(
    private val deviceId: () -> String,
    private val activeOwner: StateFlow<String?>,
    private val store: ConversationStore,
    private val transport: OutboundTransport,
    /** The peer key messages are encrypted to (the phone-wide key store), if any. */
    private val peerDeviceKey: (peerDeviceId: String) -> ByteArray?,
    /** The owner's stored record of the peer: its visibility and the key it trusted. */
    private val peerRecord: suspend (peerDeviceId: String, ownerUserId: String) -> PeerProfile?,
    private val securityMode: StateFlow<MessagingSecurityMode>,
    private val centerFactory: (ownerUserId: String) -> OwnerMessageCenter,
    private val appScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : MessagingRepository {

    private companion object {
        const val TAG = "MessagingEngine"
        const val SUMMARY_TRIGGER = ""
        /** Payload type the app has always stored for outgoing text. */
        const val OUTGOING_TEXT_PAYLOAD = 0

        /**
         * How far back the active owner's sent messages count as possible queued bundles. DTN drops
         * a bundle once it is older than its store-and-forward TTL (checked every few seconds, also
         * for bundles reloaded after a restart), so twice the TTL covers every bundle still queued.
         */
        const val OWN_BUNDLE_WINDOW_MS = 2 * DTNConfig.STORE_AND_FORWARD_TTL_MS
    }

    /**
     * The active owner's sent message ids (= bundle ids) with their send times. Loaded once per
     * owner from the store, then kept current by [send]; cleared on every owner change. It fails
     * closed: until the load finishes, or when it fails, a bundle counts as carried for others.
     */
    private data class OwnBundles(val owner: String?, val sentAt: Map<String, Long> = emptyMap())

    private val ownBundles = MutableStateFlow(OwnBundles(owner = null))
    private var ownBundlesLoad: Job? = null

    private val _conversationChanges = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val conversationChanges: SharedFlow<String> = _conversationChanges.asSharedFlow()

    private val centerLock = Any()
    private var center: OwnerMessageCenter? = null
    private var centerOwner: String? = null
    private val currentCenter = MutableStateFlow<OwnerMessageCenter?>(null)

    /** Every persisted message (incoming and outgoing); used by the legacy binder API. */
    val messageEvents: Flow<MessageEntity> =
        currentCenter.flatMapLatest { it?.messageEvents ?: emptyFlow() }

    init {
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            activeOwner.collect { owner ->
                syncCenter(owner)
                trackOwnBundles(owner)
            }
        }
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            currentCenter.collectLatest { active ->
                active?.messageEvents?.collect { entity ->
                    val local = deviceId()
                    if (entity.senderID != local) {
                        _conversationChanges.emit(if (entity.receiverID == local) entity.senderID else entity.receiverID)
                    }
                }
            }
        }
    }

    /** Makes the attached centre match [owner]; detaches the previous one (F6). */
    private fun syncCenter(owner: String?): OwnerMessageCenter? = synchronized(centerLock) {
        if (owner == centerOwner) return center
        center?.detach()
        center = owner?.let { id ->
            runCatching { centerFactory(id) }
                .onFailure { DataLog.e(TAG, "Unable to create message centre", it) }
                .getOrNull()
        }
        centerOwner = if (center != null) owner else null
        currentCenter.value = center
        center
    }

    /** Starts a fresh own-bundle set for [owner] and loads its recent sent messages once. */
    private fun trackOwnBundles(owner: String?) {
        if (owner == ownBundles.value.owner) return
        ownBundlesLoad?.cancel()
        ownBundles.value = OwnBundles(owner)
        if (owner == null) return
        ownBundlesLoad = appScope.launch(ioDispatcher) {
            val since = clock() - OWN_BUNDLE_WINDOW_MS
            val loaded = runCatching { store.getOutgoingMessageTimes(deviceId(), owner, since) }
                .onFailure { DataLog.e(TAG, "Own bundle lookup failed", it) }
                .getOrDefault(emptyMap())
            ownBundles.update { if (it.owner == owner) it.copy(sentAt = loaded + it.sentAt) else it }
        }
    }

    /** Adds a just-stored outgoing message, dropping entries too old to still be queued. */
    private fun rememberOwnBundle(owner: String, bundleId: String, sentAt: Long) {
        val cutoff = clock() - OWN_BUNDLE_WINDOW_MS
        ownBundles.update { current ->
            if (current.owner != owner) {
                current
            } else {
                current.copy(sentAt = current.sentAt.filterValues { it >= cutoff } + (bundleId to sentAt))
            }
        }
    }

    override fun observeConversation(peerDeviceId: String, limit: Int): Flow<List<ConversationMessage>> =
        activeOwner.flatMapLatest { owner ->
            if (owner == null) return@flatMapLatest flowOf(emptyList())
            val rows: Flow<List<StoredMessageEntity>> = _conversationChanges
                .onSubscription { emit(peerDeviceId) }
                .filter { it == peerDeviceId }
                .conflate()
                .mapLatest { queryConversation(peerDeviceId, owner, limit) }
            combine(rows, transport.deliveryStatus) { stored, statuses ->
                val local = deviceId()
                stored.map { DeliveryMapper.toConversationMessage(it, local, statuses) }
            }
        }.flowOn(ioDispatcher)

    override fun observeConversationSummaries(): Flow<List<ConversationSummary>> =
        activeOwner.flatMapLatest { owner ->
            if (owner == null) return@flatMapLatest flowOf(emptyList())
            val rows: Flow<List<StoredMessageEntity>> = _conversationChanges
                .onSubscription { emit(SUMMARY_TRIGGER) }
                .conflate()
                .mapLatest { queryLatest(owner) }
            combine(rows, transport.deliveryStatus) { stored, statuses ->
                val local = deviceId()
                stored.map { DeliveryMapper.toSummary(it, local, statuses) }.sortedByDescending { it.lastAt }
            }
        }.flowOn(ioDispatcher)

    override val relayQueue: Flow<RelayQueueSnapshot> =
        combine(transport.deliveryStatus, ownBundles) { _, own ->
            DeliveryMapper.toRelayQueue(transport.relayQueueSnapshot(), own.sentAt.keys)
        }.distinctUntilChanged().flowOn(ioDispatcher)

    override suspend fun sendText(peerDeviceId: String, text: String): SendResult =
        appScope.async(ioDispatcher) { send(peerDeviceId, text) }.await()

    private suspend fun send(peerDeviceId: String, text: String): SendResult {
        val owner = activeOwner.value ?: return SendResult.Failed(SendFailure.NO_SESSION)
        val record = runCatching { peerRecord(peerDeviceId, owner) }
            .onFailure { DataLog.w(TAG, "Visibility lookup failed", it) }
            .getOrNull()
        val visibility = record?.visibility
        if (visibility == PeerVisibility.BLOCKED) return SendResult.Failed(SendFailure.PEER_BLOCKED)

        val trustedOnly = securityMode.value == MessagingSecurityMode.REQUIRE_TRUSTED
        val verifiedKey = if (trustedOnly) {
            if (visibility != PeerVisibility.TRUSTED) return SendResult.Failed(SendFailure.RECIPIENT_NOT_TRUSTED)
            // Without the peer's public key the handler would fall back to a random key (F5/S2).
            val deviceKey = peerDeviceKey(peerDeviceId) ?: return SendResult.Failed(SendFailure.NO_PEER_KEY)
            // Trust is for the key this account compared, not whatever the phone-wide store holds now.
            if (!PeerKeyRules.isTrustedKeyCurrent(record?.publicKey, deviceKey)) {
                return SendResult.Failed(SendFailure.RECIPIENT_NOT_TRUSTED)
            }
            deviceKey
        } else {
            null
        }

        val center = syncCenter(owner) ?: return SendResult.Failed(SendFailure.NO_SESSION)
        val startedAt = clock()
        val bytes = text.toByteArray(Charsets.UTF_8)
        val bundleId = runCatching {
            if (verifiedKey != null) {
                // Encrypted to the key checked above, never to whatever the store holds by then.
                transport.sendSigned(peerDeviceId, bytes, verifiedKey)
            } else {
                transport.sendOpen(peerDeviceId, bytes)
            }
        }.onFailure { DataLog.e(TAG, "Transport failed", it) }.getOrNull()
            ?: return SendResult.Failed(
                when {
                    verifiedKey == null -> SendFailure.UNKNOWN
                    // The transport refuses when the store no longer holds the checked key.
                    !PeerKeyRules.isTrustedKeyCurrent(verifiedKey, peerDeviceKey(peerDeviceId)) ->
                        SendFailure.RECIPIENT_NOT_TRUSTED
                    else -> SendFailure.ENCRYPTION_UNAVAILABLE
                }
            )

        // Backstop: DTN's own visibility policy refused the bundle. Not persisted.
        if (transport.deliveryStatus.value[bundleId] == DTNMessageState.FAILED) {
            return SendResult.Failed(if (trustedOnly) SendFailure.RECIPIENT_NOT_TRUSTED else SendFailure.PEER_BLOCKED)
        }

        // Stored with the bundle's own creation time while DTN holds it, so timestamp + TTL is
        // exactly the window DTN keeps retrying for (bundles sent directly are already gone).
        val sentAt = bundleCreatedAt(bundleId) ?: startedAt
        val saved = runCatching {
            center.saveOutgoingMessage(bundleId, peerDeviceId, OUTGOING_TEXT_PAYLOAD, bytes, sentAt)
        }.onFailure { DataLog.e(TAG, "Failed to persist outgoing message", it) }.getOrDefault(false)
        if (saved) rememberOwnBundle(owner, bundleId, sentAt) else DataLog.w(TAG, "Outgoing message was sent but not stored")
        _conversationChanges.emit(peerDeviceId)
        return SendResult.Sent(bundleId)
    }

    private fun bundleCreatedAt(bundleId: String): Long? =
        runCatching { transport.relayQueueSnapshot().own.firstOrNull { it.bundleId == bundleId }?.createdAt }
            .getOrNull()

    private suspend fun queryConversation(peer: String, owner: String, limit: Int): List<StoredMessageEntity> =
        runCatching { store.getConversationMessages(deviceId(), peer, owner, limit.takeIf { it > 0 }) }
            .onFailure { DataLog.e(TAG, "Conversation query failed", it) }
            .getOrDefault(emptyList())

    private suspend fun queryLatest(owner: String): List<StoredMessageEntity> =
        runCatching { store.getLatestMessagesByPeer(deviceId(), owner) }
            .onFailure { DataLog.e(TAG, "Summary query failed", it) }
            .getOrDefault(emptyList())

    /** History for the legacy binder API (ChatActivity). */
    suspend fun conversationHistory(peerDeviceId: String, limit: Int? = null): List<StoredMessageEntity> {
        val owner = activeOwner.value ?: return emptyList()
        return runCatching { store.getConversationMessages(deviceId(), peerDeviceId, owner, limit) }
            .getOrDefault(emptyList())
    }
}
