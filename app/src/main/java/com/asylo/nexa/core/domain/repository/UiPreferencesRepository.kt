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

    /**
     * Set when a sign-out reset Trusted-only message security to Open: the [com.asylo.nexa.core.domain.util.AccountTag]
     * of the account that signed out (never its user ID), so only that account is told, once, after
     * its next sign-in. Null when nothing is pending.
     */
    val securityResetNoticeFor: StateFlow<String?>
    fun setSecurityResetNoticeFor(accountTag: String?)

    /** The legacy trust reset turned contacts back to Open; the shell asks to verify them again, once. */
    val legacyTrustNoticePending: StateFlow<Boolean>
    fun setLegacyTrustNoticePending(pending: Boolean)
}
