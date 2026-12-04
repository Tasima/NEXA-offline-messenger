// AppDatabaseQueries - Read queries and one-off data fixes added for the redesign (no schema change).
package com.asylo.nexa.data.local

import android.content.ContentValues
import android.database.Cursor
import androidx.core.database.sqlite.transaction
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.StoredMessageEntity

/*
 * Kept outside AppDatabase (already over the 400-line limit). Table and column names below are
 * the storage contract (docs/ARCHITECTURE.md) and must match AppDatabase exactly.
 */
private const val T_MESSAGES = "messages"
private const val T_PEERS = "peers"
private const val C_ID = "message_id"
private const val C_SENDER = "sender_id"
private const val C_RECEIVER = "receiver_id"
private const val C_PAYLOAD_TYPE = "payload_type"
private const val C_CONTENT = "content"
private const val C_TIMESTAMP = "timestamp"
private const val C_IS_LOCAL = "is_local"
private const val C_OWNER = "owner_user_id"
private const val C_VISIBILITY = "visibility"
private const val C_PEER_DEVICE_ID = "device_id"
private const val C_PEER_PUBLIC_KEY = "public_key"
private const val C_PEER_IDENTITY_HASH = "identity_hash"

/** Text payload types: 0 = outgoing as stored by the app, 1 = DTNConfig.TYPE_P2P_MESSAGE. */
private const val TEXT_PAYLOAD_TYPES = "(0, 1)"

/**
 * The newest text message exchanged with each peer, newest conversation first.
 *
 * Ties on the latest timestamp are resolved by the most recently inserted row, and the Kotlin
 * `distinctBy` guarantees exactly one row per peer.
 */
fun AppDatabase.getLatestMessagePerPeer(ownerUserId: String, localDeviceId: String): List<StoredMessageEntity> {
    val peerExpr = "CASE WHEN $C_SENDER = ? THEN $C_RECEIVER ELSE $C_SENDER END"
    val scope = "$C_OWNER = ? AND ($C_SENDER = ? OR $C_RECEIVER = ?) AND $C_PAYLOAD_TYPE IN $TEXT_PAYLOAD_TYPES"
    val sql = """
        SELECT m.*, (CASE WHEN m.$C_SENDER = ? THEN m.$C_RECEIVER ELSE m.$C_SENDER END) AS conv_peer
        FROM $T_MESSAGES m
        JOIN (
            SELECT $peerExpr AS peer, MAX($C_TIMESTAMP) AS max_ts
            FROM $T_MESSAGES
            WHERE $scope
            GROUP BY peer
        ) latest
          ON latest.peer = (CASE WHEN m.$C_SENDER = ? THEN m.$C_RECEIVER ELSE m.$C_SENDER END)
         AND m.$C_TIMESTAMP = latest.max_ts
        WHERE m.$C_OWNER = ? AND (m.$C_SENDER = ? OR m.$C_RECEIVER = ?) AND m.$C_PAYLOAD_TYPE IN $TEXT_PAYLOAD_TYPES
        ORDER BY m.$C_TIMESTAMP DESC, m.rowid DESC
    """.trimIndent()
    val local = localDeviceId
    val args = arrayOf(
        local,                          // select conv_peer
        local, ownerUserId, local, local, // inner peerExpr + scope
        local,                          // join peer expression
        ownerUserId, local, local       // outer filter
    )
    val rows = mutableListOf<Pair<String, StoredMessageEntity>>()
    readableDatabase.rawQuery(sql, args).use { cursor ->
        val peerIndex = cursor.getColumnIndexOrThrow("conv_peer")
        while (cursor.moveToNext()) {
            rows += cursor.getString(peerIndex) to cursor.toStoredMessage()
        }
    }
    return rows.distinctBy { it.first }.map { it.second }
}

/**
 * IDs and send times of the messages [ownerUserId] sent from this device at or after [sinceMillis].
 * Outgoing messages are stored under their DTN bundle ID, so these are the account's own bundles.
 */
fun AppDatabase.getOutgoingMessageTimes(
    ownerUserId: String,
    localDeviceId: String,
    sinceMillis: Long,
): Map<String, Long> {
    val sql = """
        SELECT $C_ID, $C_TIMESTAMP FROM $T_MESSAGES
        WHERE $C_OWNER = ? AND $C_SENDER = ? AND $C_TIMESTAMP >= ?
    """.trimIndent()
    val times = HashMap<String, Long>()
    readableDatabase.rawQuery(sql, arrayOf(ownerUserId, localDeviceId, sinceMillis.toString())).use { cursor ->
        while (cursor.moveToNext()) {
            times[cursor.getString(0)] = cursor.getLong(1)
        }
    }
    return times
}

/**
 * Resets every TRUSTED peer to OPEN. Those rows come from the v7 `trusted = 1` migration, not from
 * comparing codes, so they cannot be honoured. A value update only: no schema change.
 *
 * @return the number of rows changed.
 */
fun AppDatabase.resetLegacyTrust(): Int {
    val values = ContentValues().apply { put(C_VISIBILITY, PeerVisibility.OPEN.name) }
    return writableDatabase.update(T_PEERS, values, "$C_VISIBILITY = ?", arrayOf(PeerVisibility.TRUSTED.name))
}

private fun Cursor.toStoredMessage(): StoredMessageEntity = StoredMessageEntity(
    messageId = getString(getColumnIndexOrThrow(C_ID)),
    senderId = getString(getColumnIndexOrThrow(C_SENDER)),
    receiverId = getString(getColumnIndexOrThrow(C_RECEIVER)),
    payloadType = getInt(getColumnIndexOrThrow(C_PAYLOAD_TYPE)),
    content = getBlob(getColumnIndexOrThrow(C_CONTENT)) ?: ByteArray(0),
    timestamp = getLong(getColumnIndexOrThrow(C_TIMESTAMP)),
    isSentByLocalDevice = getInt(getColumnIndexOrThrow(C_IS_LOCAL)) == 1,
    ownerUserId = getString(getColumnIndexOrThrow(C_OWNER))
)

/**
 * Changes only the visibility column of one peer row. A targeted UPDATE (rather than the
 * CONFLICT_REPLACE upsert) leaves every other stored field untouched: handshake time, relay
 * attempt, identity hash, key and the raw `last_interaction` value.
 *
 * @return the updated profile, or null when the peer is unknown for [ownerUserId].
 */
fun AppDatabase.updatePeerVisibility(deviceId: String, ownerUserId: String, visibility: PeerVisibility): PeerProfile? {
    val values = ContentValues().apply { put(C_VISIBILITY, visibility.name) }
    val changed = writableDatabase.update(
        T_PEERS,
        values,
        "$C_PEER_DEVICE_ID = ? AND $C_OWNER = ?",
        arrayOf(deviceId, ownerUserId)
    )
    return if (changed > 0) getPeer(deviceId, ownerUserId) else null
}

/**
 * Reads one peer row and writes the row [merge] makes of it (CONFLICT_REPLACE, as upsertPeer), in
 * one exclusive write transaction. Every peer write goes through the primary connection
 * ([updatePeerVisibility] is one UPDATE, [trustPeerKey] its own transaction), so one made meanwhile
 * either lands before the read, and [merge] sees it, or waits until this commits: a row decided
 * from an older read never replaces a newer write. [merge] runs inside the transaction, so it must
 * be quick and must not touch the database.
 *
 * @return the row as read back after the commit (a write that waited for it may already show).
 */
fun AppDatabase.mergePeer(deviceId: String, ownerUserId: String, merge: (PeerProfile?) -> PeerProfile): PeerProfile? {
    writableDatabase.transaction {
        val next = merge(getPeer(deviceId, ownerUserId))
        upsertPeer(
            deviceId = deviceId,
            displayName = next.displayName,
            lastEndpoint = next.lastEndpointId,
            lastSeen = next.lastSeen,
            visibility = next.visibility,
            handshakeTimestamp = next.handshakeTimestamp,
            publicKey = next.publicKey,
            serviceId = next.serviceId,
            identityHash = next.identityHash,
            ownerUserId = ownerUserId,
            lastInteraction = next.lastInteraction,
            lastRelayAttempt = next.lastRelayAttempt,
        )
    }
    return getPeer(deviceId, ownerUserId)
}

/**
 * Marks one peer row TRUSTED and pins [publicKey] as its key, in one transaction, so the row never
 * holds TRUSTED next to a key other than the one compared. Every other field is kept. When the key
 * changes, `identity_hash` is recomputed from the row's name and service id, as upsertPeerProfile
 * does; otherwise it is left as stored.
 *
 * @return the updated profile, or null when the peer is unknown for [ownerUserId].
 */
fun AppDatabase.trustPeerKey(deviceId: String, ownerUserId: String, publicKey: ByteArray): PeerProfile? {
    val db = writableDatabase
    return db.transaction {
        val row = getPeer(deviceId, ownerUserId) ?: return@transaction null
        val hash = if (row.publicKey?.contentEquals(publicKey) == true) {
            row.identityHash
        } else {
            PeerProfile.computeIdentityFingerprint(row.displayName, row.serviceId, publicKey)
        }
        val values = ContentValues().apply {
            put(C_VISIBILITY, PeerVisibility.TRUSTED.name)
            put(C_PEER_PUBLIC_KEY, publicKey)
            put(C_PEER_IDENTITY_HASH, hash)
        }
        val changed = db.update(T_PEERS, values, "$C_PEER_DEVICE_ID = ? AND $C_OWNER = ?", arrayOf(deviceId, ownerUserId))
        if (changed > 0) getPeer(deviceId, ownerUserId) else null
    }
}
