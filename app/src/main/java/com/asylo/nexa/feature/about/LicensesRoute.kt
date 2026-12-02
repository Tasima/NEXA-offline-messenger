// LicensesRoute - Entry point of the open-source licences list (both graphs).
package com.asylo.nexa.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Licences (blueprint 5.20): a static Kotlin list with expandable rows.
 *
 * P5 builds:
 * - Confirmed: AndroidX / Compose, Kotlin, zxing and zxing-embedded, Material Symbols (all
 *   Apache-2.0); libsodium (ISC); Play services (Google terms).
 * - Verify before listing: lazysodium (MPL-2.0), JNA, libsodium-jni.
 */
@Composable
fun LicensesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_licenses), onBack = onBack, modifier = modifier)
}
