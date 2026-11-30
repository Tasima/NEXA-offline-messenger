// SettingsRepository - Session and user preference persistence.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    /** Live view of [getMessagingSecurityMode]; resets to OPEN on [clearSession]. */
    val messagingSecurityModeFlow: StateFlow<MessagingSecurityMode>

    fun isRememberMeEnabled(): Boolean
    fun setRememberMeEnabled(enabled: Boolean)
    fun rememberUser(userId: String)
    fun getRememberedUserId(): String?
    fun clearRememberedUser()
    fun setActiveUserId(userId: String?)
    fun getActiveUserId(): String?
    fun shouldAutoLogin(): Boolean
    fun clearSession()
    fun getMessagingSecurityMode(): MessagingSecurityMode
    fun setMessagingSecurityMode(mode: MessagingSecurityMode)
    fun isTrustedMessagingRequired(): Boolean
}
