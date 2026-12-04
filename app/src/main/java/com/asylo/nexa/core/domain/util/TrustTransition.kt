// TrustTransition - When a peer's visibility change counts as "<name> is trusted".
package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerVisibility

/** Shared by the chat and contact details, which both announce a trust given on a Verify they opened. */
object TrustTransition {

    /** A change to TRUSTED from a known, non-trusted visibility (never the first value seen). */
    fun becameTrusted(previous: PeerVisibility?, current: PeerVisibility): Boolean =
        previous != null && previous != PeerVisibility.TRUSTED && current == PeerVisibility.TRUSTED
}
