// HandshakeVisibilityRule - Decides peer visibility and stored key when a handshake arrives.
package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerVisibility

object HandshakeVisibilityRule {

    class Decision(
        val visibility: PeerVisibility,
        val keyToPersist: ByteArray?,
        val keyChanged: Boolean,
    )

    /**
     * - New peer: OPEN.
     * - BLOCKED stays BLOCKED.
     * - A missing incoming key never erases the stored one.
     * - TRUSTED drops to OPEN when the key changes, or when a key first appears for a peer that was
     *   trusted without one (trust must come from comparing codes for the current key).
     */
    fun decide(existing: PeerVisibility?, storedKey: ByteArray?, incomingKey: ByteArray?): Decision {
        val keyToPersist = incomingKey ?: storedKey
        val keyChanged = incomingKey != null && storedKey != null && !incomingKey.contentEquals(storedKey)
        val visibility = when {
            existing == null -> PeerVisibility.OPEN
            existing == PeerVisibility.BLOCKED -> PeerVisibility.BLOCKED
            existing == PeerVisibility.TRUSTED && (keyChanged || (storedKey == null && incomingKey != null)) ->
                PeerVisibility.OPEN
            else -> existing
        }
        return Decision(visibility, keyToPersist, keyChanged)
    }
}
