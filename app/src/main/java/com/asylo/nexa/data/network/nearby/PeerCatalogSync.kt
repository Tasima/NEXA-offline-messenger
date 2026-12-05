// PeerCatalogSync - Keeps NearbyService's peer catalog in step with the stored peer rows.
package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.data.DataLog
import com.asylo.nexa.data.repository.PeerWrite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Re-reads every peer row the active owner's [writes] touch and hands it to [apply], so every row
 * written through DatabaseRepository (handshakes, Find device's save, trust and visibility
 * changes) shows up in `NetworkingRepository.peerContacts`. Writes for any other owner are
 * ignored, and a failed read only skips that write.
 *
 * Every apply, synced ([start]) or direct ([applyWritten]), and every full reload ([reloadAll])
 * reads and applies inside one lock, so they happen in the order of their reads and the catalog
 * always ends on the last stored row: an older result can't land after a newer row was applied.
 */
internal class PeerCatalogSync(
    private val writes: Flow<PeerWrite>,
    private val activeOwner: () -> String?,
    private val load: suspend (deviceId: String, ownerUserId: String) -> PeerProfile?,
    private val apply: (PeerProfile) -> Unit,
) {
    private val lock = Mutex()

    /** Subscribes before returning, so no write made after [start] is missed. */
    fun start(scope: CoroutineScope): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        writes.collect { write -> applyStored(write.deviceId, write.ownerUserId) }
    }

    /**
     * For a caller that just wrote [written] (setPeerVisibility, trustPeerKey) and needs the
     * catalog to show its write before it returns: applies the row as stored now, not [written].
     * A handshake that changed the row after that write (a key change dropping TRUSTED) is synced
     * on its own; applying [written] could land after that sync and leave the older row in memory.
     */
    suspend fun applyWritten(written: PeerProfile) = applyStored(written.deviceId, written.ownerUserId)

    /**
     * Runs [reload] (read [ownerUserId]'s stored rows, then replace the catalog with them) inside the
     * lock, if that owner is still active. A row written while it reads is applied after it by its
     * own sync, so the reload's older snapshot can't overwrite it.
     */
    suspend fun reloadAll(ownerUserId: String, reload: suspend () -> Unit) = lock.withLock {
        if (ownerUserId == activeOwner()) reload()
    }

    private suspend fun applyStored(deviceId: String, ownerUserId: String) = lock.withLock {
        if (ownerUserId != activeOwner()) return@withLock
        val profile = try {
            load(deviceId, ownerUserId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            DataLog.w(TAG, "Failed to reload a saved peer", error)
            null
        }
        if (profile != null && profile.ownerUserId == activeOwner()) apply(profile)
    }

    private companion object {
        const val TAG = "PeerCatalogSync"
    }
}
