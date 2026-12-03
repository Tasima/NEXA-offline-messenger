// PeerWrites - Announces the peer rows DatabaseRepository writes, so in-memory catalogs can follow.
package com.asylo.nexa.data.repository

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** The peer row of [deviceId] owned by [ownerUserId] was inserted or changed. */
data class PeerWrite(val deviceId: String, val ownerUserId: String)

/**
 * Hot, non-replaying feed of [PeerWrite]s. Publishing never suspends: a subscriber that falls more
 * than [BUFFER] writes behind loses the oldest ones, and writes made while nobody subscribes are not
 * kept (a new subscriber loads the stored rows itself).
 */
internal class PeerWriteFeed {
    private val writes = MutableSharedFlow<PeerWrite>(
        extraBufferCapacity = BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val flow: SharedFlow<PeerWrite> = writes.asSharedFlow()

    fun publish(deviceId: String, ownerUserId: String) {
        writes.tryEmit(PeerWrite(deviceId, ownerUserId))
    }

    private companion object {
        const val BUFFER = 64
    }
}
