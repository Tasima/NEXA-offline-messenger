// YouRoute - Entry point of the You tab (own identity, fingerprint, QR code).
package com.asylo.nexa.feature.identity

import android.os.Build
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * You tab root (blueprint 5.10; [YouScreen]). Back returns to Chats (shell rule).
 *
 * - Identity card: photo (Standard) or identicon, name, @username, Standard / Ghost chip;
 *   "Device fingerprint" FingerprintText(Full, Grid) with copy; "Shared by every account on this
 *   phone". Key missing -> [Set up keys] (`initializeDeviceKeys`).
 * - QR card (240dp, dark modules on #E8E8EC): honest copy that it only contains the device ID.
 *   [Scan a code] -> [onOpenScanner]; [Share] (hidden in Ghost; FileProvider
 *   `cacheDir/images/nexa_qr_code.png`, no storage permission).
 * - Rows: Edit profile (Standard only), Connectivity & power, Safety, Groups, About.
 */
@Composable
fun YouRoute(
    onOpenSettings: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenControlPanel: () -> Unit,
    onOpenSafety: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val context = LocalContext.current
    val viewModel: YouViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                YouViewModel(
                    session = features.sessionRepository,
                    accounts = features.accountRepository,
                    identity = features.identityRepository,
                    deviceId = features.deviceIdProvider,
                    images = AndroidIdentityImages(context.applicationContext.contentResolver),
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.identity_you_fp_copied)

    // Each return to this tab re-reads the photo: Edit profile may have replaced it.
    LaunchedEffect(Unit) { viewModel.onAction(YouAction.Refresh) }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is YouEvent.ShareQr -> scope.launch {
                val shared = try {
                    shareQrImage(context, event.bitmap)
                } catch (e: CancellationException) {
                    // The tab left mid-write: nothing failed, so no "Couldn't share" on return.
                    viewModel.onAction(YouAction.ShareCancelled)
                    throw e
                } catch (_: RuntimeException) {
                    false
                }
                viewModel.onAction(YouAction.ShareFinished(shared))
            }
            is YouEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    YouScreen(
        state = state,
        onAction = viewModel::onAction,
        navigation = YouNavigation(
            onOpenSettings = onOpenSettings,
            onOpenScanner = onOpenScanner,
            onOpenProfileEdit = onOpenProfileEdit,
            onOpenControlPanel = onOpenControlPanel,
            onOpenSafety = onOpenSafety,
            onOpenGroups = onOpenGroups,
            onOpenAbout = onOpenAbout,
        ),
        onFingerprintCopied = {
            // Android 13+ confirms clipboard copies itself; a snackbar would duplicate it.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
            }
        },
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
