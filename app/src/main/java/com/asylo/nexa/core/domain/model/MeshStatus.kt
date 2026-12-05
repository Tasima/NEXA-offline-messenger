// MeshStatus - Lifecycle of the local mesh (advertising + discovery).
package com.asylo.nexa.core.domain.model

data class MeshStatus(
    val phase: MeshPhase = MeshPhase.Idle,
    val advertisingPaused: Boolean = false,
    val discoveryPaused: Boolean = false,
)

/**
 * - [Starting]: the radios were asked to start and the transport hasn't confirmed either yet.
 * - [Running]: the transport advertises, discovers or holds a connection (or both radios are
 *   paused, so there is nothing to start).
 * - [Failed]: [Failed.reason] is Nearby's message, or one of the `REASON_` values below
 *   ([REASON_RELAY_PAUSED] when Android stopped a running relay).
 */
sealed interface MeshPhase {
    data object Idle : MeshPhase
    data object Starting : MeshPhase
    data object Running : MeshPhase
    data class Failed(val reason: String?) : MeshPhase
    data object Stopped : MeshPhase

    companion object {
        /** The Nearby permissions are missing. */
        const val REASON_PERMISSIONS = "permissions"

        /**
         * The transport never confirmed a start nor reported a failure in time: outcome unknown.
         * The screens show it as "couldn't start" on purpose: after the timeout nothing works, so
         * that is true, and the controller turns it Running if the radios still come up.
         */
        const val REASON_START_TIMEOUT = "start-timeout"

        /** The start failed without a message. */
        const val REASON_START_FAILED = "start-failed"

        /** Encryption, DTN or the messaging engine could not be set up, so the radios never started. */
        const val REASON_CORE_FAILED = "core-failed"

        /**
         * Android stopped the relay's foreground service (the Android 15+ dataSync time limit), so
         * the radios were stopped too. Not a start failure: a restart from the screens resumes it.
         */
        const val REASON_RELAY_PAUSED = "relay-paused"
    }
}

/** Android paused the relay ([MeshPhase.REASON_RELAY_PAUSED]); the screens offer a restart. */
val MeshPhase.isRelayPaused: Boolean
    get() = this == MeshPhase.Failed(MeshPhase.REASON_RELAY_PAUSED)
