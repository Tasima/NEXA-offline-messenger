// ShellNoticeViewModel - One-time notices after sign-in: missing keys, security reset, trust reset.
package com.asylo.nexa.shell

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.core.domain.util.AccountTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A notice the signed-in shell shows once as a short snackbar. */
enum class ShellNotice(@param:StringRes val message: Int) {
    /** This sign-in could not set up the device's encryption keys (docs/ARCHITECTURE.md, "Session"). */
    KeysUnavailable(R.string.shell_notice_keys_unavailable),

    /**
     * This account's last sign-out reset Trusted-only message security to Open
     * (docs/ARCHITECTURE.md, "Session").
     */
    SecurityReset(R.string.shell_notice_security_reset),

    /**
     * The one-time legacy trust reset turned unverified trusted contacts back to Open
     * (docs/ARCHITECTURE.md, "Session").
     */
    LegacyTrustReset(R.string.shell_notice_legacy_trust_reset),
}

sealed interface ShellNoticeAction {
    /** [notice] stayed on screen until it timed out or was dismissed. */
    data class Shown(val notice: ShellNotice) : ShellNoticeAction
}

/**
 * Lives in the signed-in user's session ViewModelStore, so the due notices are read once per
 * session. They wait in a queue and [current] is the one to show now. A notice leaves the queue,
 * and its persisted flag is cleared, only on [ShellNoticeAction.Shown]: one cut off by a rotation
 * or by the app going to the background is shown again from the start, and one that was shown is
 * never repeated, in this session or the next.
 *
 * Notices are state rather than one-shot events on purpose: an event drained by a composition that
 * is then disposed would be lost for the rest of the session.
 *
 * @param keysReady from the signed-in account; false queues [ShellNotice.KeysUnavailable].
 * @param userId the signed-in account; [ShellNotice.SecurityReset] is queued only when it is the
 *  account whose sign-out reset the mode (SessionController drops the flag for anyone else).
 */
class ShellNoticeViewModel(
    keysReady: Boolean,
    userId: String,
    private val uiPreferences: UiPreferencesRepository,
) : ViewModel() {

    private val queue = ArrayDeque<ShellNotice>()
    private val _current = MutableStateFlow<ShellNotice?>(null)

    /** The notice to show now, in the order of [ShellNotice]; null once every one was shown. */
    val current: StateFlow<ShellNotice?> = _current.asStateFlow()

    init {
        if (!keysReady) queue += ShellNotice.KeysUnavailable
        if (uiPreferences.securityResetNoticeFor.value == AccountTag.of(userId)) queue += ShellNotice.SecurityReset
        if (uiPreferences.legacyTrustNoticePending.value) queue += ShellNotice.LegacyTrustReset
        _current.value = queue.firstOrNull()
    }

    fun onAction(action: ShellNoticeAction) {
        when (action) {
            is ShellNoticeAction.Shown -> acknowledge(action.notice)
        }
    }

    private fun acknowledge(notice: ShellNotice) {
        // A late or repeated acknowledgement changes nothing.
        if (queue.firstOrNull() != notice) return
        queue.removeFirst()
        when (notice) {
            // Not persisted: it follows the account's keysReady for this session.
            ShellNotice.KeysUnavailable -> Unit
            ShellNotice.SecurityReset -> uiPreferences.setSecurityResetNoticeFor(null)
            ShellNotice.LegacyTrustReset -> uiPreferences.setLegacyTrustNoticePending(false)
        }
        _current.value = queue.firstOrNull()
    }

    companion object {
        fun factory(keysReady: Boolean, userId: String, uiPreferences: UiPreferencesRepository) = viewModelFactory {
            initializer { ShellNoticeViewModel(keysReady, userId, uiPreferences) }
        }
    }
}
