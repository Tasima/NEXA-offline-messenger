// LicensesRoute - Entry point of the open-source licences list (both graphs).
package com.asylo.nexa.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Licences (blueprint 5.20): a static Kotlin list ([OpenSourceLicenses]) with expandable rows.
 * Nothing here changes, so there is no ViewModel; the expanded rows live in `rememberSaveable`.
 */
@Composable
fun LicensesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LicensesScreen(onBack = onBack, modifier = modifier)
}
