// FindDeviceUiState - State, actions and events of "find this scanned device nearby".
package com.asylo.nexa.feature.identity.finddevice

import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.ui.UiText

enum class FindPhase { Checking, Blocked, Connecting, NotFound }

/**
 * @property deviceIdPrefix "3F2A 91C0": a device-ID prefix, explicitly not a fingerprint.
 * @property knownPeer the device already has a stored profile for this account (so "message
 *   anyway" only opens its chat and never overwrites what is stored).
 * @property trustedOnly Trusted-only mode is on: an unknown device can't receive messages.
 * @property sheetVisible the NotFound sheet is showing (it can be dismissed and reopened).
 * @property busy an Unblock or Save is running.
 */
@Immutable
data class FindDeviceUiState(
    val deviceIdPrefix: String,
    val phase: FindPhase = FindPhase.Checking,
    val knownPeer: Boolean = false,
    val trustedOnly: Boolean = false,
    val sheetVisible: Boolean = false,
    val busy: Boolean = false,
) {
    /** A new device can be saved only in Open mode; a known one can always open its chat. */
    val canMessageAnyway: Boolean get() = knownPeer || !trustedOnly
}

sealed interface FindDeviceAction {
    /** Cancel button, top-bar back and system back: stop searching, never open the chat. */
    data object Cancel : FindDeviceAction
    data object Unblock : FindDeviceAction
    data object Retry : FindDeviceAction
    data object ShowOptions : FindDeviceAction
    data object DismissSheet : FindDeviceAction
    data object MessageAnyway : FindDeviceAction
    data object OpenNearby : FindDeviceAction
}

sealed interface FindDeviceEvent {
    data class OpenChat(val deviceId: String) : FindDeviceEvent
    data object Close : FindDeviceEvent
    data object OpenNearby : FindDeviceEvent
    data class ShowMessage(val message: UiText) : FindDeviceEvent
}
