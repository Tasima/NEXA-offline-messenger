// ProfileEditRoute - Entry point of Edit profile (Standard accounts only).
package com.asylo.nexa.feature.identity.profile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.identity.AndroidIdentityImages
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the "Profile saved" snackbar shows before the screen closes. */
internal const val SAVED_DWELL_MS = 1_200L

/**
 * Edit profile (blueprint 5.17; [ProfileEditScreen]). Standard only: a Ghost restoring a saved
 * back stack sees [GhostNotApplicableScreen] here.
 *
 * - Top bar [Save] (enabled when dirty and valid); Back with unsaved changes -> Discard dialog.
 * - Photo: PhotoPicker (`PickVisualMedia(ImageOnly)`, no storage permission), decoded off main,
 *   centre-cropped to 256², JPEG 80. "Your photo stays on this phone. Peers never receive it."
 * - Username availability excludes the own account; first / last name with the plain-text warning;
 *   names that would read as a Ghost handle are rejected.
 * - SECURITY: Change password -> [onChangePassword].
 * - Save: `updateCurrentUserProfile`, `refreshLocalDisplayName`, `refreshAccount`, then a
 *   "Profile saved" snackbar and back.
 */
@Composable
fun ProfileEditRoute(
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val context = LocalContext.current
    val viewModel: ProfileEditViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ProfileEditViewModel(
                    session = features.sessionRepository,
                    accounts = features.accountRepository,
                    networking = features.networkingRepository,
                    images = AndroidIdentityImages(context.applicationContext.contentResolver),
                    identity = features.identityRepository,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.identity_profile_saved)
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onAction(ProfileEditAction.PhotoPicked(uri.toString()))
    }

    // Pop exactly once, whether the dwell after saving ends or the user presses back first.
    val currentOnBack by rememberUpdatedState(onBack)
    var closed by remember { mutableStateOf(false) }
    val close = {
        if (!closed) {
            closed = true
            currentOnBack()
        }
    }

    BackHandler(enabled = state.dirty || state.saving) { viewModel.onAction(ProfileEditAction.Back) }

    // Driven by state, not a one-shot event: a rotation during the dwell restarts it (snackbar and
    // close) instead of leaving a locked form behind.
    LaunchedEffect(state.saved) {
        if (state.saved) {
            launch { snackbarHostState.showSnackbar(savedMessage) }
            delay(SAVED_DWELL_MS)
            close()
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ProfileEditEvent.Close -> close()
            is ProfileEditEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    ProfileEditScreen(
        state = state,
        fields = remember(viewModel) { ProfileEditFields(viewModel.username, viewModel.firstName, viewModel.lastName) },
        onAction = viewModel::onAction,
        onPickPhoto = {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onChangePassword = onChangePassword,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
