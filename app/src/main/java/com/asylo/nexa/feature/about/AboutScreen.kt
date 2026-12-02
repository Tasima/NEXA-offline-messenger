// AboutScreen - Stateless About: version, honest protection sheet, own fingerprint, licences.
package com.asylo.nexa.feature.about

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** The "How NEXA protects you" points, in reading order (blueprint 5.20). */
internal val ProtectionPoints: List<Int> = listOf(
    R.string.about_protects_no_servers,
    R.string.about_protects_open_mode,
    R.string.about_protects_trusted_only,
    R.string.about_protects_no_forward_secrecy,
    R.string.about_protects_one_key,
    R.string.about_protects_relays,
    R.string.about_protects_incoming,
    R.string.about_protects_no_receipts,
)

/**
 * About (blueprint 5.20).
 *
 * @param versionLabel "NEXA 1.0 (1)", read from PackageManager by the route.
 */
@Composable
fun AboutScreen(
    state: AboutUiState,
    versionLabel: String,
    onAction: (AboutAction) -> Unit,
    onOpenLicenses: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    Scaffold(
        modifier = modifier,
        topBar = { NexaTopBar(title = stringResource(R.string.about_title), onNavigate = onBack) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            AboutHeader(versionLabel)
            SectionHeader(stringResource(R.string.about_section_privacy))
            SettingsRow(
                title = stringResource(R.string.about_protects_title),
                subtitle = stringResource(R.string.about_protects_subtitle),
                icon = NexaIcons.Lock,
                trailing = SettingsTrailing.Chevron,
                onClick = { onAction(AboutAction.OpenProtection) },
            )
            state.ownFingerprint?.let { OwnFingerprint(it) }
            SectionHeader(stringResource(R.string.about_section_legal))
            SettingsRow(
                title = stringResource(R.string.about_licence_title),
                trailing = SettingsTrailing.Value(stringResource(R.string.about_licence_value)),
                icon = NexaIcons.Info,
            )
            SettingsRow(
                title = stringResource(R.string.about_licenses_row),
                subtitle = stringResource(R.string.about_licenses_row_subtitle),
                trailing = SettingsTrailing.Chevron,
                onClick = onOpenLicenses,
            )
        }
    }
    if (state.showProtectionSheet) {
        ProtectionSheet(onDismiss = { onAction(AboutAction.DismissProtection) })
    }
}

@Composable
private fun AboutHeader(versionLabel: String) {
    val colors = NexaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painter = painterResource(NexaIcons.NexaMark), contentDescription = null, modifier = Modifier.size(72.dp))
        Text(
            text = versionLabel,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun OwnFingerprint(fingerprint: FingerprintUi) {
    val colors = NexaTheme.colors
    SectionHeader(stringResource(R.string.about_section_this_phone))
    NexaCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.about_fingerprint_title),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
        )
        FingerprintText(fp = fingerprint, form = FingerprintForm.Short, modifier = Modifier.padding(top = 4.dp))
        Text(
            text = stringResource(R.string.about_fingerprint_note),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtectionSheet(onDismiss: () -> Unit) {
    val colors = NexaTheme.colors
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.about_protects_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.about_protects_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            ProtectionPoints.forEach { ProtectionPoint(it) }
        }
    }
}

@Composable
private fun ProtectionPoint(@StringRes text: Int) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(icon = NexaIcons.Info, contentDescription = null, tint = NexaTheme.colors.onSurfaceMuted, size = 20.dp)
        Text(
            text = stringResource(text),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = NexaTheme.colors.onSurface,
        )
    }
}

@NexaPreviews
@Composable
private fun AboutScreenPreview() {
    NexaTheme(reducedMotion = true) {
        AboutScreen(
            state = AboutUiState(
                ownFingerprint = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158"),
            ),
            versionLabel = "NEXA 1.0 (1)",
            onAction = {},
            onOpenLicenses = {},
            onBack = {},
        )
    }
}
