// UiPreferencesRepository - Device-wide UI preferences (not tied to an account).
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.ReduceMotion
import kotlinx.coroutines.flow.StateFlow

interface UiPreferencesRepository {
    val reduceMotion: StateFlow<ReduceMotion>
    fun setReduceMotion(value: ReduceMotion)

    /** Standard-mode "Block screenshots"; off by default. */
    val screenSecurity: StateFlow<Boolean>
    fun setScreenSecurity(enabled: Boolean)

    val permissionsPrimerDone: StateFlow<Boolean>
    fun setPermissionsPrimerDone(done: Boolean)

    /** Whether the runtime-permission [group] has been requested at least once. */
    fun wasAsked(group: String): Boolean
    fun markAsked(group: String)

    /** One-time reset of legacy (unverified) TRUSTED rows to OPEN. */
    val legacyTrustResetDone: Boolean
    fun setLegacyTrustResetDone(done: Boolean)
}
