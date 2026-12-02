// AboutRoute - Entry point of About NEXA (both graphs).
package com.asylo.nexa.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * About (blueprint 5.20). Used in the signed-out graph (from Welcome) and the signed-in graph
 * (from You and Settings): read the session to decide whether to show the own fingerprint.
 *
 * P5 builds:
 * - Mark, "NEXA x.y (code)" from PackageManager; licence Apache-2.0; Licences -> [onOpenLicenses].
 * - "How NEXA protects you" sheet: no servers; Open mode = plain text; Trusted-only = secretbox
 *   with verified peers; no forward secrecy; one key per phone shared by all accounts; relays see
 *   who talks to whom; incoming messages aren't authenticated; no delivery receipts.
 * - Own Short fingerprint, only when signed in.
 */
@Composable
fun AboutRoute(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_about), onBack = onBack, modifier = modifier)
}
