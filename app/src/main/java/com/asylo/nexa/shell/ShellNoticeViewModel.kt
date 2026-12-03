// ShellNoticeViewModel - One-time notices after sign-in: missing keys, security reset, trust reset.
package com.asylo.nexa.shell

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** A notice the signed-in shell shows once as a short snackbar. */
enum class ShellNotice(@StringRes val message: Int) {
    /** This sign-in could not set up the device's encryption keys (blueprint 5.2). */
    KeysUnavailable(R.string.shell_notice_keys_unavailable),

    /** The last sign-out reset Trusted-only message security to Open (blueprint 5.15). */
    SecurityReset(R.string.shell_notice_security_reset),

    /** The one-time legacy trust reset turned unverified trusted contacts back to Open (R26). */
    LegacyTrustReset(R.string.shell_notice_legacy_trust_reset),
}

sealed interface ShellNoticeAction {
    /** [notice] was on screen until it timed out or was dismissed. */
    data class Shown(val notice: ShellNotice) : ShellNoticeAction
}

/**
 * Lives in the signed-in user's session ViewModelStore, so the pending notices are read once per
 * session and a rotation never repeats them. The persisted flags are cleared only after a notice
 * was shown: one interrupted by a rotation or process death comes back after the next sign-in.
 *
 * @param keysReady from the signed-in account; false emits [ShellNotice.KeysUnavailable].
 */
class ShellNoticeViewModel(
    keysReady: Boolean,
    private val uiPreferences: UiPreferencesRepository,
) : ViewModel() {

    private val pending = Channel<ShellNotice>(Channel.BUFFERED)

    /** Each pending notice, once, in the order above. */
    val notices: Flow<ShellNotice> = pending.receiveAsFlow()

    init {
        if (!keysReady) pending.trySend(ShellNotice.KeysUnavailable)
        if (uiPreferences.securityResetNoticePending.value) pending.trySend(ShellNotice.SecurityReset)
        if (uiPreferences.legacyTrustNoticePending.value) pending.trySend(ShellNotice.LegacyTrustReset)
    }

    fun onAction(action: ShellNoticeAction) {
        when (action) {
            is ShellNoticeAction.Shown -> when (action.notice) {
                // Not persisted: it follows the account's keysReady for this session.
                ShellNotice.KeysUnavailable -> Unit
                ShellNotice.SecurityReset -> uiPreferences.setSecurityResetNoticePending(false)
                ShellNotice.LegacyTrustReset -> uiPreferences.setLegacyTrustNoticePending(false)
            }
        }
    }

    companion object {
        fun factory(keysReady: Boolean, uiPreferences: UiPreferencesRepository) = viewModelFactory {
            initializer { ShellNoticeViewModel(keysReady, uiPreferences) }
        }
    }
}
