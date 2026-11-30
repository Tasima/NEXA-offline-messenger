// MeshController - Starts, stops and pauses the local mesh (advertising and discovery).
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.MeshStatus
import kotlinx.coroutines.flow.StateFlow

interface MeshController {
    val status: StateFlow<MeshStatus>

    /** Starts the mesh if a user is signed in; respects the pause flags. Safe to call repeatedly. */
    fun ensureStarted()

    suspend fun restartDiscovery()

    /** Stop, short pause, start. */
    suspend fun restartAll()

    fun setAdvertisingPaused(paused: Boolean)
    fun setDiscoveryPaused(paused: Boolean)

    suspend fun disconnect(deviceId: String)

    /** Stops radios and the messaging service without tearing down the shared mesh objects. */
    suspend fun stopForSignOut()
}
