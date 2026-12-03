// NearbyService - Manages Nearby peer discovery, connections, and data transport.
// Created by Tasima Hapazari.
// Date: 2025-08-22
package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.HandshakeVisibilityRule
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.domain.util.ProfileUtils
import com.asylo.nexa.data.DataLog
import com.asylo.nexa.data.crypto.KeyManager
import com.asylo.nexa.data.network.dtn.DTNMessageManager
import com.asylo.nexa.data.repository.DatabaseRepository
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.Toast
import androidx.annotation.MainThread
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Central wrapper around Nearby Connections. Handles discovery, connection lifecycle,
 * identity handshake, and acts as a bridge between endpoint IDs (Nearby) and
 * long-lived device IDs used throughout the mesh/DTN layers.
 */
class NearbyService(
    private val context: Context,
    private val serviceId: String,
    /** Supplies this device's stable id (owned by the app shell). */
    private val deviceIdProvider: () -> String,
    /** Supplies the signed-in user id, or null when signed out. */
    private val activeUserIdProvider: () -> String?,
    /** AppModule passes its shared instances so key and owner caches never split (N1). */
    private val keyManager: KeyManager = KeyManager(context),
    private val databaseRepository: DatabaseRepository = DatabaseRepository(context)
) : NetworkingRepository {

    private companion object {
        private const val TAG = "NearbyService"
        private const val HANDSHAKE_PREFIX = "NEXA_HANDSHAKE|"
        private const val HEARTBEAT_PREFIX = "NEXA_HEARTBEAT|"
        private const val KEEP_PEER_MS = 5 * 60_000L
        private const val HEARTBEAT_INTERVAL_MS = 60_000L
        private const val MIN_TOUCH_UPDATE_MS = 1_000L
        /** Advertised and requester name when nobody is signed in (never the phone model). */
        private const val FALLBACK_NAME = "NEXA"
    }

    private val connectionsClient: ConnectionsClient = Nearby.getConnectionsClient(context)
    private val strategy = Strategy.P2P_CLUSTER
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val endpointPeers = ConcurrentHashMap<String, PeerEntity>()
    private val endpointToDevice = ConcurrentHashMap<String, String>()
    private val deviceToEndpoint = ConcurrentHashMap<String, String>()
    private val connectedEndpoints: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val connectionAttempts = ConnectionAttempts()

    private val state = NearbyStateHolder()
    override val connectivity: StateFlow<ConnectivityState> get() = state.connectivity
    override val events: SharedFlow<NetworkingEvent> get() = state.events
    override val keyChangedPeers: StateFlow<Set<String>> get() = state.keyChangedPeers

    @Volatile private var cachedLocalDisplayName: String? = null
    @Volatile private var currentAdvertisingName: String? = null

    @Volatile private var isAdvertising = false
    @Volatile private var isDiscovering = false
    private var heartbeatJob: Job? = null

    private val peerCatalog = ConcurrentHashMap<String, PeerProfile>()
    @Volatile private var cachedOwnerUserId: String? = null
    private val _peerContacts = MutableStateFlow<Map<String, PeerProfile>>(emptyMap())
    override val peerContacts: StateFlow<Map<String, PeerProfile>> = _peerContacts
    @Deprecated("Use peerContacts instead")
    val trustedContacts: StateFlow<Map<String, PeerProfile>> = peerContacts

    private val _discoveredPeers = MutableStateFlow<Map<String, PeerEntity>>(emptyMap())
    override val discoveredPeers: StateFlow<Map<String, PeerEntity>> = _discoveredPeers

    private var dtnMessageManager: DTNMessageManager? = null
    @Volatile var onHandshakeCompleted: ((peerDeviceId: String, timestamp: Long) -> Unit)? = null

    /** Per-account trust against the phone-wide key store (sign-in reconciliation, trusting). */
    private val accountKeys = AccountPeerKeys(
        deviceStoreKey = keyManager::getPeerPublicKey,
        loadPeer = databaseRepository::findPeerProfile,
        writeVisibility = databaseRepository::updatePeerVisibility,
        writeTrust = databaseRepository::trustPeerKey,
    )

    init {
        // Peers saved without a handshake (Find device) reach peerContacts too.
        PeerCatalogSync(
            writes = databaseRepository.peerWrites,
            activeOwner = { cachedOwnerUserId },
            load = databaseRepository::getPeerProfile,
            apply = ::upsertPeerCatalog,
        ).start(scope)
        scope.launch {
            cachedLocalDisplayName = resolveLocalDisplayName()
            preloadPersistedPeers()
        }
    }


    private suspend fun resolveOwnerUserId(): String? {
        val appOwnerId = activeUserIdProvider()
        val resolved = appOwnerId ?: databaseRepository.getActiveOwnerUserId()
        if (resolved != cachedOwnerUserId) {
            cachedOwnerUserId = resolved
            peerCatalog.clear()
            refreshPeerContactsState()
            resolved?.let { loadPeersForOwner(it) }
        }
        return resolved
    }

    // showToast: marshals toast display onto main thread to keep UX responsive during background operations.
    private fun showToast(message: String, duration: Int = Toast.LENGTH_SHORT) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, duration).show()
        }
    }

    // endpointLabel: builds human-friendly label combining endpoint and cached device id.
    private fun endpointLabel(endpointId: String): String {
        val peer = endpointPeers[endpointId]
        return peer?.deviceDisplayName
            ?: peer?.endpointName
            ?: endpointId
    }

    private val deviceId: String get() = deviceIdProvider()

    private val deviceDisplayName: String get() = cachedLocalDisplayName ?: FALLBACK_NAME

    /** Attach the DTN manager so payloads can be delegated once the service is ready. */
    // attachDTNManager: wires DTN bridge so routing callbacks can leverage Nearby events.
    fun attachDTNManager(manager: DTNMessageManager) {
        // Tasima: called once post-permission; DTN manager drives long-lived routing decisions.
        dtnMessageManager = manager
        syncPeerCatalogWithDtn()
    }

    // ---------- Nearby callbacks ----------

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val peer = PeerEntity(
                endpointId = endpointId,
                endpointName = info.endpointName,
                serviceId = serviceId
            )
            updatePeer(peer)
        }

        override fun onEndpointLost(endpointId: String) {
            removePeer(endpointId)
        }
    }

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            // Incoming connections are accepted automatically.
            connectionsClient.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectedEndpoints.add(endpointId)
                    publishConnectivity()
                    touchPeer(endpointId)
                    ensureHeartbeatLoop()
                    sendHandshake(endpointId)
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    DataLog.w(TAG, "Connection rejected")
                    state.emit(NetworkingEvent.ConnectionRejected(endpointId))
                }
                ConnectionsStatusCodes.STATUS_ERROR -> {
                    DataLog.e(TAG, "Connection error")
                    state.emit(NetworkingEvent.ConnectionError(endpointId))
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            EndpointLinks.forget(endpointId, connectedEndpoints, endpointToDevice, deviceToEndpoint)
            endpointPeers.remove(endpointId)
            pushPeerUpdate()
            cancelHeartbeatLoopIfIdle()
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) {
                DataLog.w(TAG, "Unsupported payload type ${payload.type}")
                return
            }

            touchPeer(endpointId)

            val bytes = payload.asBytes() ?: return
            val text = bytes.toString(Charsets.UTF_8)
            when {
                text.startsWith(HANDSHAKE_PREFIX) -> {
                    handleHandshake(endpointId, text.removePrefix(HANDSHAKE_PREFIX))
                    return
                }
                text.startsWith(HEARTBEAT_PREFIX) -> {
                    handleHeartbeat(endpointId)
                    return
                }
            }

            val manager = dtnMessageManager
            if (manager != null) {
                scope.launch {
                    try {
                        manager.handleIncomingPayload(endpointId, payload)
                    } catch (t: Throwable) {
                        DataLog.e(TAG, "Failed to delegate payload to DTN layer", t)
                    }
                }
            } else {
                DataLog.w(TAG, "DTN manager not attached; dropping a payload")
            }
        }

        // Only BYTES payloads are used, and they arrive whole in onPayloadReceived.
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    // ---------- Public API ----------

    @MainThread
    // startAdvertising: kicks off Nearby advertising with adaptive strategy and updates local catalog.
    override fun startAdvertising(
        deviceName: String,
        onSuccess: (() -> Unit)?,
        onFailure: ((Exception) -> Unit)?
    ) {
        if (isAdvertising) {
            if (currentAdvertisingName == deviceName) {
                onSuccess?.invoke()
                return
            }
            stopAdvertising()
        }

        val options = AdvertisingOptions.Builder().setStrategy(strategy).build()
        connectionsClient.startAdvertising(deviceName, serviceId, lifecycleCallback, options)
            .addOnSuccessListener(executor) {
                DataLog.d(TAG, "Advertising started")
                isAdvertising = true
                currentAdvertisingName = deviceName
                publishConnectivity()
                onSuccess?.invoke()
            }
            .addOnFailureListener(executor) { e ->
                val apiException = e as? ApiException
                if (apiException?.statusCode == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING) {
                    DataLog.w(TAG, "Already advertising; keeping the new name")
                    isAdvertising = true
                    currentAdvertisingName = deviceName
                    publishConnectivity()
                    onSuccess?.invoke()
                } else {
                    DataLog.e(TAG, "Advertising failed", e)
                    isAdvertising = false
                    currentAdvertisingName = null
                    publishConnectivity()
                    state.emit(NetworkingEvent.AdvertisingFailed(e.localizedMessage))
                    onFailure?.invoke(Exception(e))
                }
            }
    }
@MainThread
    // stopAdvertising: halts advertising and clears handles to keep battery usage low.
    override fun stopAdvertising() {
        if (!isAdvertising) {
            DataLog.d(TAG, "Advertising already stopped")
            return
        }
        connectionsClient.stopAdvertising()
        isAdvertising = false
        currentAdvertisingName = null
        publishConnectivity()
        DataLog.d(TAG, "Stopped advertising")
    }

    // refreshLocalDisplayName: pushes latest profile name to Nearby so peers see current identity.
    override fun refreshLocalDisplayName() {
        cachedLocalDisplayName = null
        scope.launch {
            val latestName = resolveLocalDisplayName()
            if (isAdvertising && currentAdvertisingName != latestName) {
                mainHandler.post {
                    if (isAdvertising) {
                        stopAdvertising()
                    }
                    startAdvertising(latestName)
                }
            }
            val endpoints = synchronized(connectedEndpoints) { connectedEndpoints.toList() }
            endpoints.forEach { sendHandshake(it) }
        }
    }
@MainThread
    // startDiscovery: initiates active scanning and registers discovery callbacks.
    override fun startDiscovery(
        onSuccess: (() -> Unit)?,
        onFailure: ((Exception) -> Unit)?
    ) {
        if (isDiscovering) {
            DataLog.d(TAG, "Discovery already active")
            onSuccess?.invoke()
            return
        }

        val options = DiscoveryOptions.Builder().setStrategy(strategy).build()
        connectionsClient.startDiscovery(serviceId, discoveryCallback, options)
            .addOnSuccessListener(executor) {
                DataLog.d(TAG, "Discovery started")
                isDiscovering = true
                publishConnectivity()
                onSuccess?.invoke()
            }
            .addOnFailureListener(executor) { e ->
                val apiException = e as? ApiException
                if (apiException?.statusCode == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING) {
                    DataLog.w(TAG, "Already discovering; treating as success")
                    isDiscovering = true
                    publishConnectivity()
                    onSuccess?.invoke()
                } else {
                    DataLog.e(TAG, "Discovery failed", e)
                    isDiscovering = false
                    publishConnectivity()
                    state.emit(NetworkingEvent.DiscoveryFailed(e.localizedMessage))
                    onFailure?.invoke(Exception(e))
                    showToast("Discovery failed: ${e.localizedMessage ?: e::class.java.simpleName}", Toast.LENGTH_LONG)
                }
            }
    }

    @MainThread
    // stopDiscovery: cancels discovery session to avoid duplicate results or battery drain.
    override fun stopDiscovery() {
        if (!isDiscovering) {
            DataLog.d(TAG, "Discovery already stopped")
            return
        }
        connectionsClient.stopDiscovery()
        isDiscovering = false
        publishConnectivity()
        DataLog.d(TAG, "Stopped discovery")
    }

    @MainThread
    override fun requestConnection(endpointId: String) = requestConnection(endpointId, deviceDisplayName)

    @MainThread
    // requestConnection: sends Nearby connection request with friendly local name.
    fun requestConnection(endpointId: String, localEndpointName: String) {
        val attempt = connectionAttempts.start(endpointId)
        connectionsClient.requestConnection(localEndpointName, endpointId, lifecycleCallback)
            .addOnSuccessListener(executor) {
                connectionAttempts.finish(attempt)
                state.emit(NetworkingEvent.ConnectionRequestSent(endpointId, endpointLabel(endpointId)))
            }
            .addOnFailureListener(executor) { e ->
                // Withdrawn through cancelConnection: the user's own Cancel, not a failure to report.
                if (connectionAttempts.finish(attempt)) {
                    DataLog.d(TAG, "Withdrawn connection request ended")
                    return@addOnFailureListener
                }
                DataLog.e(TAG, "Connection request failed", e)
                state.emit(NetworkingEvent.ConnectionRequestFailed(endpointId, endpointLabel(endpointId), e.localizedMessage))
                showToast("Connection request to ${endpointLabel(endpointId)} failed: ${e.localizedMessage ?: e::class.java.simpleName}", Toast.LENGTH_LONG)
            }
    }

    // disconnectFromEndpoint: drops active connection and scrubs tracking maps.
    override fun disconnectFromEndpoint(endpointId: String) {
        connectionsClient.disconnectFromEndpoint(endpointId)
        lifecycleCallback.onDisconnected(endpointId)
    }

    /**
     * Withdraws a pending request (Nearby's disconnectFromEndpoint also cancels one) or drops the
     * link, but keeps the endpoint in [discoveredPeers]: the row the user cancelled stays listed.
     * If withdrawing fails the request's Task, that failure is neither toasted nor reported.
     */
    @MainThread
    override fun cancelConnection(endpointId: String) {
        connectionAttempts.withdraw(endpointId)
        runCatching { connectionsClient.disconnectFromEndpoint(endpointId) }
            .onFailure { DataLog.w(TAG, "Failed to cancel a connection", it) }
        EndpointLinks.forget(endpointId, connectedEndpoints, endpointToDevice, deviceToEndpoint)
        publishConnectivity()
        cancelHeartbeatLoopIfIdle()
    }

    // shutdown: stops discovery/advertising and clears scheduled work for app exit.
    override fun shutdown() {
        stopAdvertising()
        stopDiscovery()
        heartbeatJob?.cancel()
        heartbeatJob = null
        connectedEndpoints.toList().forEach { connectionsClient.disconnectFromEndpoint(it) }
        connectedEndpoints.clear()
        endpointPeers.clear()
        endpointToDevice.clear()
        deviceToEndpoint.clear()
        _discoveredPeers.value = emptyMap()
        publishConnectivity()
        scope.cancel()
        executor.shutdown()
    }

    override fun disconnectAll() {
        // Subset of shutdown(): the scope and executor stay alive so the mesh can restart.
        heartbeatJob?.cancel()
        heartbeatJob = null
        connectedEndpoints.toList().forEach { endpoint ->
            runCatching { connectionsClient.disconnectFromEndpoint(endpoint) }
                .onFailure { DataLog.w(TAG, "Failed to disconnect an endpoint", it) }
        }
        connectedEndpoints.clear()
        endpointPeers.clear()
        endpointToDevice.clear()
        deviceToEndpoint.clear()
        pushPeerUpdate()
    }

    override suspend fun onActiveOwnerChanged(ownerId: String?) {
        cachedOwnerUserId = ownerId
        peerCatalog.clear()
        refreshPeerContactsState()
        dtnMessageManager?.replacePeerVisibilities(emptyMap())
        cachedLocalDisplayName = null
        state.resetForOwnerChange()
        if (ownerId != null) {
            // Loading also reconciles the account's peer keys with the key store.
            runCatching { loadPeersForOwner(ownerId) }.onFailure { DataLog.e(TAG, "Failed to load peers", it) }
            refreshLocalDisplayName()
        }
    }

    override suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile? {
        // Trust must pin the compared key: only trustPeerKey may set TRUSTED.
        if (visibility == PeerVisibility.TRUSTED) return null
        val ownerId = resolveOwnerUserId() ?: return null
        val updated = databaseRepository.updatePeerVisibility(deviceId, ownerId, visibility) ?: return null
        upsertPeerCatalog(updated)
        return updated
    }

    override suspend fun trustPeerKey(deviceId: String, comparedKey: KeyFingerprint): PeerProfile? {
        val ownerId = resolveOwnerUserId() ?: return null
        val trusted = accountKeys.trust(deviceId, ownerId, comparedKey) ?: return null
        upsertPeerCatalog(trusted)
        state.clearKeyChanged(deviceId)
        return trusted
    }

    // ---------- Device/endpoint helpers ----------

    // isDeviceConnected: verifies mapping contains active endpoint for given device id.
    override fun isDeviceConnected(deviceId: String): Boolean {
        val endpoint = deviceToEndpoint[deviceId] ?: return false
        return connectedEndpoints.contains(endpoint)
    }

    // isEndpointConnected: quick check for active endpoint membership.
    override fun isEndpointConnected(endpointId: String): Boolean = connectedEndpoints.contains(endpointId)

    // getConnectedDeviceIds: returns list of devices with healthy connections for UI/reporting.
    override fun getConnectedDeviceIds(): List<String> = deviceToEndpoint.keys.filter { isDeviceConnected(it) }

    // resolveDeviceId: maps endpoint back to long-lived device identifier.
    override fun resolveDeviceId(endpointId: String): String? = endpointToDevice[endpointId]

    // resolveEndpoint: converts device id to current Nearby endpoint if present.
    override fun resolveEndpoint(deviceId: String): String? = deviceToEndpoint[deviceId]

    override suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long): Boolean {
        if (isDeviceConnected(deviceId)) {
            return true
        }

        val candidateEndpoints = LinkedHashSet<String>()
        resolveEndpoint(deviceId)?.let { candidateEndpoints.add(it) }

        synchronized(endpointPeers) {
            endpointPeers.entries.firstOrNull { it.value.deviceId == deviceId }?.key?.let { candidateEndpoints.add(it) }
        }

        if (candidateEndpoints.isEmpty()) {
            val ownerId = resolveOwnerUserId()
            if (ownerId != null) {
                try {
                    databaseRepository.getPeerProfile(deviceId, ownerId)?.lastEndpointId?.let { candidateEndpoints.add(it) }
                } catch (t: Throwable) {
                    DataLog.w(TAG, "Failed to look up a peer for reconnection", t)
                }
            }
        }

        if (candidateEndpoints.isEmpty()) {
            peerCatalog[deviceId]?.lastEndpointId?.let { candidateEndpoints.add(it) }
        }

        if (candidateEndpoints.isEmpty()) {
            return false
        }

        for (endpoint in candidateEndpoints) {
            withContext(Dispatchers.Main) {
                try {
                    requestConnection(endpoint)
                } catch (e: Exception) {
                    DataLog.e(TAG, "Connection request failed", e)
                }
            }

            if (awaitConnection(deviceId, timeoutMs)) {
                return true
            }
        }

        return isDeviceConnected(deviceId)
    }

    suspend fun sendPayloadToDevice(deviceId: String, payload: Payload): Boolean {
        val endpointId = resolveEndpoint(deviceId)
        if (endpointId == null) {
            DataLog.w(TAG, "No active endpoint for the device")
            return false
        }
        return sendPayloadInternal(endpointId, payload)
    }

    suspend fun sendPayloadToEndpoint(endpointId: String, payload: Payload): Boolean {
        return sendPayloadInternal(endpointId, payload)
    }

    // ---------- Internal helpers ----------

    private suspend fun sendPayloadInternal(endpointId: String, payload: Payload): Boolean {
        val sent = try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    connectionsClient.sendPayload(endpointId, payload)
                        .addOnSuccessListener { cont.resume(true) }
                        .addOnFailureListener { e ->
                            DataLog.e(TAG, "Failed to send a payload", e)
                            cont.resume(false)
                        }
                }
            }
        } catch (e: Exception) {
            DataLog.e(TAG, "Error sending a payload", e)
            false
        }
        if (sent) {
            touchPeer(endpointId)
        }
        return sent
    }

    // touchPeer: refreshes last-seen timestamp so purge/heartbeat logic stays accurate.
    private fun touchPeer(endpointId: String, timestamp: Long = System.currentTimeMillis()) {
        val peer = endpointPeers[endpointId] ?: return
        if (timestamp - peer.lastSeenMillis < MIN_TOUCH_UPDATE_MS) {
            return
        }
        state.markPeerContact(timestamp)
        endpointPeers[endpointId] = peer.touch(timestamp)
        pushPeerUpdate()
    }

    // updatePeer: merge incoming peer data into catalog and notify observers.
    private fun updatePeer(peer: PeerEntity) {
        val existing = endpointPeers[peer.endpointId]
        val merged = if (existing != null) {
            existing.copy(
                endpointName = peer.endpointName.takeUnless { it.isBlank() } ?: existing.endpointName,
                serviceId = peer.serviceId,
                deviceId = peer.deviceId ?: existing.deviceId,
                deviceDisplayName = peer.deviceDisplayName ?: existing.deviceDisplayName,
                publicKey = peer.publicKey ?: existing.publicKey
            )
        } else {
            peer
        }

        endpointPeers[peer.endpointId] = merged.touch()
        pushPeerUpdate()
        schedulePurge()
    }

    // removePeer: cleans caches when a connection drops to prevent stale listings.
    private fun removePeer(endpointId: String) {
        endpointPeers.remove(endpointId)
        val deviceId = endpointToDevice.remove(endpointId)
        if (deviceId != null) {
            deviceToEndpoint.remove(deviceId)
            dtnMessageManager?.removePeer(deviceId)
        }
        pushPeerUpdate()
    }

    // pushPeerUpdate: emits current peer snapshot through state flow for UI consumption.
    private fun pushPeerUpdate() {
        _discoveredPeers.value = endpointPeers.toMap()
        publishConnectivity()
    }

    private fun publishConnectivity() {
        state.publish(
            isAdvertising = isAdvertising,
            isDiscovering = isDiscovering,
            advertisedName = currentAdvertisingName,
            connectedEndpointIds = connectedEndpoints.toSet(),
            connectedDeviceIds = getConnectedDeviceIds().toSet(),
            discoveredEndpointCount = endpointPeers.size
        )
    }

    private suspend fun preloadPersistedPeers() {
        try {
            val ownerId = resolveOwnerUserId() ?: return
            loadPeersForOwner(ownerId)
        } catch (e: Exception) {
            DataLog.e(TAG, "Failed to preload peers", e)
        }
    }

    /**
     * Every path that makes an owner's catalog active (sign-in and restore, the owner fallback in
     * resolveOwnerUserId, the startup preload) comes through here, so each one reconciles: the key
     * store is phone-wide and keeps learning keys while nobody is signed in, so a row's key may no
     * longer be the key messages are encrypted to. Those rows are flagged and lose trust.
     */
    private suspend fun loadPeersForOwner(ownerId: String) {
        val persisted = databaseRepository.getPeerProfiles(ownerId)
        val reconciled = accountKeys.reconcile(ownerId, persisted)
        // Another account became active meanwhile: its own load fills the catalog and flags.
        if (cachedOwnerUserId != ownerId) return
        peerCatalog.clear()
        reconciled.rows.forEach { profile -> peerCatalog[profile.deviceId] = profile }
        refreshPeerContactsState()
        syncPeerCatalogWithDtn()
        reconciled.keyChanged.forEach(state::markKeyChanged)
    }
    // upsertPeerCatalog: persists profile changes to the DB so state survives restarts.
    private fun upsertPeerCatalog(profile: PeerProfile) {
        val ownerId = cachedOwnerUserId
        if (ownerId != null && profile.ownerUserId == ownerId) {
            peerCatalog[profile.deviceId] = profile
            refreshPeerContactsState()
            notifyDtnAboutPeer(profile)
        }
    }

    // refreshPeerContactsState: recomputes derived contact lists to feed chips and filters.
    private fun refreshPeerContactsState() {
        _peerContacts.value = peerCatalog.toMap()
    }

    // syncPeerCatalogWithDtn: hands peer roster to DTN layer so routing reflects latest connections.
    private fun syncPeerCatalogWithDtn() {
        val manager = dtnMessageManager ?: return
        if (peerCatalog.isEmpty()) {
            manager.replacePeerVisibilities(emptyMap())
            return
        }
        val snapshot = peerCatalog.mapValues { it.value.visibility }
        manager.replacePeerVisibilities(snapshot)
    }

    // notifyDtnAboutPeer: informs DTN manager about peer visibility + endpoint bindings.
    private fun notifyDtnAboutPeer(profile: PeerProfile) {
        val manager = dtnMessageManager ?: return
        manager.updatePeerVisibility(profile.deviceId, profile.visibility)
    }

    private var purgeJobLaunched = false
    // schedulePurge: sets up periodic purge job to clean stale peers.
    private fun schedulePurge() {
        if (purgeJobLaunched) return
        purgeJobLaunched = true
        scope.launch {
            try {
                while (true) {
                    delay(5_000)
                    purgeStalePeers()
                }
            } finally {
                purgeJobLaunched = false
            }
        }
    }

    // ensureHeartbeatLoop: starts heartbeat coroutine to keep link liveness tracked.
    private fun ensureHeartbeatLoop() {
        if (heartbeatJob?.isActive == true) {
            return
        }
        heartbeatJob = scope.launch {
            try {
                DataLog.d(TAG, "Heartbeat loop started")
                while (isActive) {
                    delay(HEARTBEAT_INTERVAL_MS)
                    val endpoints = connectedEndpoints.toList()
                    if (endpoints.isEmpty()) {
                        continue
                    }
                    for (endpointId in endpoints) {
                        if (!connectedEndpoints.contains(endpointId)) {
                            continue
                        }
                        // A failed heartbeat is not fatal: Nearby reports a dead link through onDisconnected.
                        sendPayloadInternal(endpointId, Payload.fromBytes(buildHeartbeatPayload()))
                    }
                }
            } catch (c: CancellationException) {
                DataLog.d(TAG, "Heartbeat loop cancelled")
            } catch (t: Throwable) {
                DataLog.e(TAG, "Heartbeat loop terminated unexpectedly", t)
            } finally {
                DataLog.d(TAG, "Heartbeat loop stopped")
                heartbeatJob = null
            }
        }
    }

    // cancelHeartbeatLoopIfIdle: stops heartbeat timer when no peers require monitoring.
    private fun cancelHeartbeatLoopIfIdle() {
        if (connectedEndpoints.isNotEmpty()) {
            return
        }
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private suspend fun awaitConnection(deviceId: String, timeoutMs: Long): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            while (!isDeviceConnected(deviceId)) {
                delay(200)
            }
            true
        } ?: false
    }

    // purgeStalePeers: removes peers that have not reported in within the retention window.
    private fun purgeStalePeers() {
        val now = System.currentTimeMillis()
        val iterator = endpointPeers.iterator()
        var changed = false
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val endpointId = entry.key
            val peer = entry.value
            if (connectedEndpoints.contains(endpointId)) {
                continue
            }
            if (now - peer.lastSeenMillis > KEEP_PEER_MS) {
                iterator.remove()
                endpointToDevice.remove(endpointId)?.let { deviceToEndpoint.remove(it) }
                changed = true
            }
        }
        if (changed) {
            pushPeerUpdate()
        }
    }

    // handleHeartbeat: a heartbeat only proves the link is alive, so it refreshes the peer's last-seen time.
    private fun handleHeartbeat(endpointId: String) {
        touchPeer(endpointId)
    }

    // handleHandshake: applies identity info from handshake and updates DTN/DB state.
    private fun handleHandshake(endpointId: String, payload: String) {
        try {
            val json = JSONObject(payload)
            val remoteDeviceId = json.getString("deviceId")
            val remoteDisplayName = json.optString("displayName").takeIf { it.isNotBlank() }
            val remoteServiceId = json.optString("serviceId").takeIf { it.isNotBlank() }
            val publicKeyBase64 = json.optString("publicKey").takeIf { it.isNotBlank() }
            val publicKey = publicKeyBase64?.takeIf { it.isNotBlank() }?.let {
                Base64.decode(it, Base64.DEFAULT)
            }

            val existing = endpointPeers[endpointId]
            val effectiveDisplayName = remoteDisplayName
                ?: existing?.deviceDisplayName
                ?: existing?.endpointName
                ?: endpointId

            val basePeer = existing ?: PeerEntity(
                endpointId = endpointId,
                endpointName = existing?.endpointName ?: endpointId,
                serviceId = serviceId
            )
            val updated = basePeer
                .withDeviceIdentity(remoteDeviceId, effectiveDisplayName, publicKey)
                .copy(serviceId = remoteServiceId ?: basePeer.serviceId)

            endpointPeers[endpointId] = updated
            endpointToDevice[endpointId] = remoteDeviceId
            deviceToEndpoint[remoteDeviceId] = endpointId
            pushPeerUpdate()
            schedulePurge()

            // Key-change invalidation (S1/F4): a different key for a known device revokes every
            // cached secret before the new key is stored. The store is phone-wide, so this runs
            // even while signed out; trust is decided per account below.
            val storedKey = keyManager.getPeerPublicKey(remoteDeviceId)
            if (HandshakeVisibilityRule.revokesDeviceKey(storedKey, publicKey)) {
                DataLog.w(TAG, "A peer's public key changed; revoking its cached keys")
                keyManager.removePeerKey(remoteDeviceId)
            }
            if (publicKey != null) {
                keyManager.storePeerPublicKey(remoteDeviceId, publicKey)
                keyManager.getDevicePrivateKey()?.let { privateKey ->
                    val sharedKey = keyManager.performKeyExchange(publicKey, privateKey)
                    keyManager.storePeerKey(remoteDeviceId, sharedKey)
                } ?: DataLog.w(TAG, "Device private key missing; cannot derive a shared key")
            }

            val now = System.currentTimeMillis()
            state.markPeerContact(now)
            publishConnectivity()
            keyManager.markHandshakeComplete(remoteDeviceId, now)
            onHandshakeCompleted?.invoke(remoteDeviceId, now)

            scope.launch {
                try {
                    val ownerId = this@NearbyService.resolveOwnerUserId() ?: return@launch
                    val existing = databaseRepository.getPeerProfile(remoteDeviceId, ownerId)
                    // This account's row key first, then the phone-wide store (see the rule's KDoc).
                    val decision = HandshakeVisibilityRule.decide(
                        existing = existing?.visibility,
                        accountKey = existing?.publicKey,
                        deviceStoreKey = storedKey,
                        incomingKey = publicKey
                    )
                    if (decision.keyChanged) {
                        state.markKeyChanged(remoteDeviceId)
                    }
                    databaseRepository.upsertPeerProfile(
                        deviceId = remoteDeviceId,
                        displayName = effectiveDisplayName,
                        lastEndpointId = endpointId,
                        lastSeen = now,
                        visibility = decision.visibility,
                        publicKey = decision.keyToPersist,
                        handshakeTimestamp = now,
                        serviceId = remoteServiceId,
                        identityHash = PeerProfile.computeIdentityFingerprint(
                            effectiveDisplayName,
                            remoteServiceId,
                            decision.keyToPersist
                        ),
                        ownerUserId = ownerId,
                        lastRelayAttempt = existing?.lastRelayAttempt
                    )
                    databaseRepository.getPeerProfile(remoteDeviceId, ownerId)?.let { upsertPeerCatalog(it) }
                    databaseRepository.cleanupOldPeers(ownerUserId = ownerId)
                    databaseRepository.cleanupConversationCache(ownerUserId = ownerId, localDeviceId = deviceId)
                } catch (persistError: Exception) {
                    DataLog.e(TAG, "Failed to persist a peer", persistError)
                }
            }

        } catch (e: Exception) {
            // Only the type: a parse error message can quote the payload (device ID, name, key).
            DataLog.e(TAG, "Failed to process handshake payload: ${e.javaClass.simpleName}")
        }
    }

    // sendHandshake: packages local identity + trust material and sends to new peer.
    private fun sendHandshake(endpointId: String) {
        scope.launch {
            try {
                val handshakeBytes = buildHandshakeMessage()
                val payload = Payload.fromBytes(handshakeBytes)
                val success = sendPayloadInternal(endpointId, payload)
                if (!success) {
                    DataLog.w(TAG, "Failed to send the handshake")
                }
            } catch (e: Exception) {
                DataLog.e(TAG, "Error sending the handshake", e)
            }
        }
    }

    // buildHeartbeatPayload: serializes current timestamp so receivers can gauge freshness.
    private fun buildHeartbeatPayload(timestampMillis: Long = System.currentTimeMillis()): ByteArray {
        return (HEARTBEAT_PREFIX + timestampMillis.toString()).toByteArray(Charsets.UTF_8)
    }

    private suspend fun resolveLocalDisplayName(): String {
        cachedLocalDisplayName?.let { return it }

        val resolved = try {
            databaseRepository.getCurrentUser()?.let { ProfileUtils.buildDisplayName(it) }
        } catch (t: Throwable) {
            DataLog.e(TAG, "Unable to load local display name", t)
            null
        }

        val finalName = resolved?.takeIf { it.isNotBlank() } ?: FALLBACK_NAME
        cachedLocalDisplayName = finalName
        return finalName
    }

    private suspend fun buildHandshakeMessage(): ByteArray {
        val displayName = resolveLocalDisplayName()
        val json = JSONObject().apply {
            put("deviceId", deviceId)
            put("displayName", displayName)
            put("serviceId", serviceId)
            maybeDevicePublicKey()?.let { put("publicKey", Base64.encodeToString(it, Base64.NO_WRAP)) }
        }
        return (HANDSHAKE_PREFIX + json.toString()).toByteArray(Charsets.UTF_8)
    }

    // maybeDevicePublicKey: fetches stored public key when trust mode requires signature exchange.
    private fun maybeDevicePublicKey(): ByteArray? {
        keyManager.getDevicePublicKey()?.let { return it }
        return try {
            keyManager.initializeDeviceKeys()?.first
        } catch (t: Throwable) {
            DataLog.w(TAG, "Unable to initialize device key pair", t)
            null
        }
    }
}






