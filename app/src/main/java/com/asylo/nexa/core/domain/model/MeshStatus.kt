// MeshStatus - Lifecycle of the local mesh (advertising + discovery).
package com.asylo.nexa.core.domain.model

data class MeshStatus(
    val phase: MeshPhase = MeshPhase.Idle,
    val advertisingPaused: Boolean = false,
    val discoveryPaused: Boolean = false,
)

sealed interface MeshPhase {
    data object Idle : MeshPhase
    data object Starting : MeshPhase
    data object Running : MeshPhase
    data class Failed(val reason: String?) : MeshPhase
    data object Stopped : MeshPhase
}
