// AboutUiState - State and actions of the About screen.
package com.asylo.nexa.feature.about

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.component.FingerprintUi

/**
 * @property ownFingerprint this phone's key fingerprint; null while signed out (About is also
 *   reachable from Welcome) or when no device key exists yet.
 */
@Immutable
data class AboutUiState(
    val ownFingerprint: FingerprintUi? = null,
    val showProtectionSheet: Boolean = false,
)

sealed interface AboutAction {
    data object OpenProtection : AboutAction
    data object DismissProtection : AboutAction
}
