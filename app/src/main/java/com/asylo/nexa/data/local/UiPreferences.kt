// UiPreferences - Plain SharedPreferences file "nexa_ui_prefs" for device-wide UI settings.
package com.asylo.nexa.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds nothing secret: only UI choices and one-time migration flags. */
class UiPreferences(context: Context) : UiPreferencesRepository {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _reduceMotion = MutableStateFlow(readReduceMotion())
    override val reduceMotion: StateFlow<ReduceMotion> = _reduceMotion.asStateFlow()

    private val _screenSecurity = MutableStateFlow(prefs.getBoolean(KEY_SCREEN_SECURITY, false))
    override val screenSecurity: StateFlow<Boolean> = _screenSecurity.asStateFlow()

    private val _primerDone = MutableStateFlow(prefs.getBoolean(KEY_PRIMER_DONE, false))
    override val permissionsPrimerDone: StateFlow<Boolean> = _primerDone.asStateFlow()

    private val _securityResetNotice = MutableStateFlow(prefs.getString(KEY_SECURITY_RESET_NOTICE_FOR, null))
    override val securityResetNoticeFor: StateFlow<String?> = _securityResetNotice.asStateFlow()

    private val _legacyTrustNotice = MutableStateFlow(prefs.getBoolean(KEY_LEGACY_TRUST_NOTICE, false))
    override val legacyTrustNoticePending: StateFlow<Boolean> = _legacyTrustNotice.asStateFlow()

    override fun setReduceMotion(value: ReduceMotion) {
        prefs.edit { putString(KEY_REDUCE_MOTION, value.name) }
        _reduceMotion.value = value
    }

    override fun setScreenSecurity(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SCREEN_SECURITY, enabled) }
        _screenSecurity.value = enabled
    }

    override fun setPermissionsPrimerDone(done: Boolean) {
        prefs.edit { putBoolean(KEY_PRIMER_DONE, done) }
        _primerDone.value = done
    }

    override fun wasAsked(group: String): Boolean = prefs.getBoolean(ASKED_PREFIX + group, false)

    override fun markAsked(group: String) {
        prefs.edit { putBoolean(ASKED_PREFIX + group, true) }
    }

    override val legacyTrustResetDone: Boolean
        get() = prefs.getBoolean(KEY_LEGACY_TRUST_RESET_DONE, false)

    override fun setLegacyTrustResetDone(done: Boolean) {
        prefs.edit { putBoolean(KEY_LEGACY_TRUST_RESET_DONE, done) }
    }

    override fun setSecurityResetNoticeFor(accountTag: String?) {
        prefs.edit {
            if (accountTag == null) remove(KEY_SECURITY_RESET_NOTICE_FOR) else putString(KEY_SECURITY_RESET_NOTICE_FOR, accountTag)
        }
        _securityResetNotice.value = accountTag
    }

    override fun setLegacyTrustNoticePending(pending: Boolean) {
        prefs.edit { putBoolean(KEY_LEGACY_TRUST_NOTICE, pending) }
        _legacyTrustNotice.value = pending
    }

    private fun readReduceMotion(): ReduceMotion {
        val raw = prefs.getString(KEY_REDUCE_MOTION, null) ?: return ReduceMotion.System
        return ReduceMotion.entries.firstOrNull { it.name == raw } ?: ReduceMotion.System
    }

    companion object {
        const val PREF_NAME = "nexa_ui_prefs"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_SCREEN_SECURITY = "screen_security"
        private const val KEY_PRIMER_DONE = "permissions_primer_done"
        private const val KEY_LEGACY_TRUST_RESET_DONE = "legacy_trust_reset_done"
        private const val KEY_SECURITY_RESET_NOTICE_FOR = "security_reset_notice_for"
        private const val KEY_LEGACY_TRUST_NOTICE = "legacy_trust_notice_pending"
        private const val ASKED_PREFIX = "asked_"
    }
}
