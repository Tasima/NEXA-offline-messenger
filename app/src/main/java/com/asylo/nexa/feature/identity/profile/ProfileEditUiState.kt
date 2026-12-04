// ProfileEditUiState - State, actions and events of Edit profile (Standard accounts only).
package com.asylo.nexa.feature.identity.profile

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.ui.UiText

/** Where the typed username stands. [Unchanged] is the account's own current name. */
enum class UsernameStatus { Unchanged, Checking, Available, Taken, Blank, TooLong, Reserved, CheckFailed }

/** Statuses that block saving (CheckFailed doesn't: the save itself re-checks the name). */
val UsernameStatus.blocksSave: Boolean
    get() = this == UsernameStatus.Checking || isError

/** Statuses shown as a field error. */
val UsernameStatus.isError: Boolean
    get() = this == UsernameStatus.Taken || this == UsernameStatus.Blank ||
        this == UsernameStatus.TooLong || this == UsernameStatus.Reserved

fun UsernameCheck.toStatus(): UsernameStatus = when (this) {
    UsernameCheck.Blank -> UsernameStatus.Blank
    UsernameCheck.TooLong -> UsernameStatus.TooLong
    UsernameCheck.Reserved -> UsernameStatus.Reserved
    UsernameCheck.Taken -> UsernameStatus.Taken
    UsernameCheck.Available -> UsernameStatus.Available
    UsernameCheck.CheckFailed -> UsernameStatus.CheckFailed
}

/**
 * Edit profile. The three text fields are ViewModel-owned `TextFieldState`s; this holds the rest.
 *
 * @property loadFailed the account couldn't be read, so nothing may be edited (saving would wipe
 *   the stored names).
 * @property photo the current or newly picked photo (256² preview), never sent to peers.
 * @property avatarKeyHex identicon seed shown when there is no [photo]: the fingerprint hex of this
 *   phone's own key, the same seed as the You tab's avatar. Null when the key can't be read.
 * @property nameReserved first + last name would read as a Ghost handle ("ghost-…").
 * @property saved the save succeeded; the screen shows a snackbar, then closes.
 */
@Immutable
data class ProfileEditUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val isGhost: Boolean = false,
    val photo: ImageBitmap? = null,
    val avatarKeyHex: String? = null,
    val photoChanged: Boolean = false,
    val photoProcessing: Boolean = false,
    val usernameStatus: UsernameStatus = UsernameStatus.Unchanged,
    val nameReserved: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val showDiscardDialog: Boolean = false,
) {
    val editable: Boolean get() = !loading && !loadFailed && !saving && !saved

    val canSave: Boolean
        get() = editable && dirty && !photoProcessing && !nameReserved && !usernameStatus.blocksSave
}

sealed interface ProfileEditAction {
    /** A PhotoPicker result, as a content URI string. */
    data class PhotoPicked(val uri: String) : ProfileEditAction
    data object Save : ProfileEditAction

    /** Top-bar or system back: asks to discard unsaved changes. */
    data object Back : ProfileEditAction
    data object ConfirmDiscard : ProfileEditAction
    data object DismissDiscard : ProfileEditAction
}

/** The save's success is state ([ProfileEditUiState.saved]), so a rotation can't lose it. */
sealed interface ProfileEditEvent {
    data object Close : ProfileEditEvent
    data class ShowMessage(val message: UiText) : ProfileEditEvent
}
