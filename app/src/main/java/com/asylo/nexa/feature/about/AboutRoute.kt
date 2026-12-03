// AboutRoute - Entry point of About NEXA (both graphs).
package com.asylo.nexa.feature.about

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * About (blueprint 5.20). Used in the signed-out graph (from Welcome) and the signed-in graph
 * (from You and Settings): the ViewModel reads the session and shows this phone's fingerprint
 * only when someone is signed in. The version comes from PackageManager.
 */
@Composable
fun AboutRoute(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val viewModel: AboutViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AboutViewModel(features.sessionRepository, features.identityRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionLabel = remember(context) { context.versionLabel() }
    AboutScreen(
        state = state,
        versionLabel = versionLabel,
        onAction = viewModel::onAction,
        onOpenLicenses = onOpenLicenses,
        onBack = onBack,
        modifier = modifier,
    )
}

/** "NEXA 1.0 (1)" from the installed package; just "NEXA" if it can't be read. */
internal fun Context.versionLabel(): String = try {
    val info = packageManager.getPackageInfo(packageName, 0)
    getString(R.string.about_version, info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info))
} catch (_: PackageManager.NameNotFoundException) {
    getString(R.string.about_version_unknown)
}
