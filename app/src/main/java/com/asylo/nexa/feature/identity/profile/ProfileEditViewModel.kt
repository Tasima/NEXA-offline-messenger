// ProfileEditViewModel - Loads, validates and saves the Standard account's name, username and photo.
package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.domain.util.ProfileUtils
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.identity.IdentityImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Edit profile (blueprint 5.17). Ghost accounts get no form ([ProfileEditUiState.isGhost]).
 *
 * - The username is checked [usernameDebounceMs] after typing stops, excluding the account's own
 *   row; a typed name equal to the current one is [UsernameStatus.Unchanged].
 * - A picked photo goes through [IdentityImages.processPickedPhoto] (256² JPEG 80, off main); the
 *   stored photo is kept when none is picked (there is no "Remove photo"). Without a photo the
 *   avatar is the account's identicon, seeded from this phone's key as on the You tab.
 * - Save: `updateCurrentUserProfile`, then `refreshLocalDisplayName` (the advertised name), then
 *   `refreshAccount` (the session's display name).
 */
class ProfileEditViewModel(
    private val session: SessionRepository,
    private val accounts: AccountRepository,
    private val networking: NetworkingRepository,
    private val images: IdentityImages,
    private val identity: IdentityRepository,
    private val usernameDebounceMs: Long = USERNAME_DEBOUNCE_MS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    val username = TextFieldState()
    val firstName = TextFieldState()
    val lastName = TextFieldState()

    private data class Original(val userId: String, val username: String, val firstName: String, val lastName: String)

    private data class Fields(val username: String, val firstName: String, val lastName: String)

    private val original = MutableStateFlow<Original?>(null)
    private val form = MutableStateFlow(ProfileEditUiState())
    private var newPhoto: ByteArray? = null

    /** Only a trigger: the values are read fresh below, so a late snapshot notification can't go stale. */
    private val fieldChanges: Flow<Fields> = snapshotFlow { readFields() }

    val state: StateFlow<ProfileEditUiState> = combine(form, fieldChanges, original) { current, _, orig ->
        evaluate(current, readFields(), orig)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), form.value)

    private val eventChannel = Channel<ProfileEditEvent>(Channel.BUFFERED)
    val events: Flow<ProfileEditEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch { load() }
    }

    fun onAction(action: ProfileEditAction) {
        when (action) {
            is ProfileEditAction.PhotoPicked -> pickPhoto(action.uri)
            ProfileEditAction.Save -> save()
            ProfileEditAction.Back -> back()
            ProfileEditAction.ConfirmDiscard -> {
                form.update { it.copy(showDiscardDialog = false) }
                send(ProfileEditEvent.Close)
            }
            ProfileEditAction.DismissDiscard -> form.update { it.copy(showDiscardDialog = false) }
        }
    }

    private suspend fun load() {
        val account = (session.session.value as? SessionState.SignedIn)?.account
        if (account == null) {
            form.update { it.copy(loading = false, loadFailed = true) }
            send(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_signed_out)))
            return
        }
        if (account.type == AccountType.GHOST) {
            form.update { it.copy(loading = false, isGhost = true) }
            return
        }
        val user = try {
            accounts.getCurrentUser()?.takeIf { it.id == account.userId }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (user == null) {
            form.update { it.copy(loading = false, loadFailed = true) }
            send(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_load_failed)))
            return
        }
        val (first, last) = ProfileUtils.extractProfileNames(user.deviceInfo)
        val loaded = Original(account.userId, user.username, first.orEmpty(), last.orEmpty())
        username.setTextAndPlaceCursorAtEnd(loaded.username)
        firstName.setTextAndPlaceCursorAtEnd(loaded.firstName)
        lastName.setTextAndPlaceCursorAtEnd(loaded.lastName)
        val photo = user.profilePicture?.takeIf { it.isNotEmpty() }?.let { images.avatar(it) }
        val avatarKeyHex = deviceKeyHex()
        original.value = loaded
        form.update { it.copy(loading = false, photo = photo, avatarKeyHex = avatarKeyHex) }
        viewModelScope.launch {
            snapshotFlow { username.text.toString().trim() }
                .distinctUntilChanged()
                .collectLatest { checkUsername(it, loaded) }
        }
    }

    /** The You tab's identicon seed: the fingerprint hex of this phone's public key. */
    private suspend fun deviceKeyHex(): String? = withContext(ioDispatcher) {
        runCatching { KeyFingerprint.ofOrNull(identity.getDevicePublicKey())?.hex }.getOrNull()
    }

    private suspend fun checkUsername(name: String, orig: Original) {
        if (name == orig.username) {
            setStatus(UsernameStatus.Unchanged)
            return
        }
        UsernamePolicy.validate(name)?.let {
            setStatus(it.toStatus())
            return
        }
        setStatus(UsernameStatus.Checking)
        delay(usernameDebounceMs)
        val check = try {
            session.checkUsername(name, excludeUserId = orig.userId).toStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            UsernameStatus.CheckFailed
        }
        setStatus(check)
    }

    private fun setStatus(status: UsernameStatus) = form.update { it.copy(usernameStatus = status) }

    private fun pickPhoto(uri: String) {
        if (!form.value.editable || form.value.photoProcessing) return
        form.update { it.copy(photoProcessing = true) }
        viewModelScope.launch {
            val processed = images.processPickedPhoto(uri)
            if (processed == null) {
                form.update { it.copy(photoProcessing = false) }
                send(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_photo_failed)))
            } else {
                newPhoto = processed.jpeg
                form.update { it.copy(photoProcessing = false, photo = processed.preview, photoChanged = true) }
            }
        }
    }

    private fun save() {
        val current = evaluate(form.value, readFields(), original.value)
        if (!current.canSave) return
        val typed = readFields()
        form.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = try {
                accounts.updateCurrentUserProfile(
                    username = typed.username.trim(),
                    firstName = typed.firstName.trim().ifEmpty { null },
                    lastName = typed.lastName.trim().ifEmpty { null },
                    profilePicture = newPhoto,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ProfileUpdateResult.Failure
            }
            onSaveResult(result)
        }
    }

    private suspend fun onSaveResult(result: ProfileUpdateResult) {
        when (result) {
            is ProfileUpdateResult.Success -> {
                // The advertised name changes first, then the session's copy of the account.
                runCatching { networking.refreshLocalDisplayName() }
                try {
                    session.refreshAccount()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The row is saved; the old name shows until the session re-reads it.
                }
                form.update { it.copy(saving = false, saved = true) }
            }
            ProfileUpdateResult.UsernameTaken -> form.update { it.copy(saving = false, usernameStatus = UsernameStatus.Taken) }
            ProfileUpdateResult.InvalidInput -> form.update { it.copy(saving = false, usernameStatus = UsernameStatus.Blank) }
            ProfileUpdateResult.NotLoggedIn -> {
                form.update { it.copy(saving = false) }
                send(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_signed_out)))
            }
            ProfileUpdateResult.Failure -> {
                form.update { it.copy(saving = false) }
                send(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_save_failed)))
            }
        }
    }

    private fun back() {
        val current = evaluate(form.value, readFields(), original.value)
        when {
            current.saving -> Unit
            current.dirty && !current.saved -> form.update { it.copy(showDiscardDialog = true) }
            else -> send(ProfileEditEvent.Close)
        }
    }

    private fun readFields() = Fields(username.text.toString(), firstName.text.toString(), lastName.text.toString())

    private fun evaluate(current: ProfileEditUiState, typed: Fields, orig: Original?): ProfileEditUiState {
        val dirty = orig != null && (
            typed.username.trim() != orig.username ||
                typed.firstName.trim() != orig.firstName ||
                typed.lastName.trim() != orig.lastName ||
                current.photoChanged
            )
        return current.copy(
            dirty = dirty,
            nameReserved = !UsernamePolicy.isDisplayNameAllowed(typed.firstName, typed.lastName),
        )
    }

    private fun send(event: ProfileEditEvent) {
        eventChannel.trySend(event)
    }

    companion object {
        const val USERNAME_DEBOUNCE_MS = 350L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
