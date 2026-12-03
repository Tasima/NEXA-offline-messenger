// PeerCatalogSync - Keeps NearbyService's peer catalog in step with peer rows written elsewhere.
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

/**
 * Re-reads every peer row the active owner's [writes] touch and hands it to [apply], so a device
 * saved through PeerRepository (e.g. Find device) also shows up in `NetworkingRepository.peerContacts`.
 * Writes for any other owner are ignored, and a failed read only skips that write.
 */
internal class PeerCatalogSync(
    private val writes: Flow<PeerWrite>,
    private val activeOwner: () -> String?,
    private val load: suspend (deviceId: String, ownerUserId: String) -> PeerProfile?,
    private val apply: (PeerProfile) -> Unit,
) {
    /** Subscribes before returning, so no write made after [start] is missed. */
    fun start(scope: CoroutineScope): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        writes.collect { write ->
            if (write.ownerUserId != activeOwner()) return@collect
            val profile = try {
                load(write.deviceId, write.ownerUserId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DataLog.w(TAG, "Failed to reload a saved peer", error)
                null
            }
            if (profile != null && profile.ownerUserId == activeOwner()) apply(profile)
        }
    }

    private companion object {
        const val TAG = "PeerCatalogSync"
    }
}
