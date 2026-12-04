// LicensesScreen - Static, expandable list of open-source licences.
package com.asylo.nexa.feature.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Licences (blueprint 5.20): one expandable row per entry of [entries]. A row's buttons open
 * the full licence text in a [LicenceTextSheet] over this screen.
 */
@Composable
fun LicensesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    entries: List<LicenseEntry> = OpenSourceLicenses,
) {
    val colors = NexaTheme.colors
    // Indices of expanded rows; survives rotation and process death.
    var expanded by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var openText by rememberSaveable { mutableStateOf<LicenceText?>(null) }
    Scaffold(
        modifier = modifier,
        topBar = { NexaTopBar(title = stringResource(R.string.licenses_title), onNavigate = onBack) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    text = stringResource(R.string.licenses_intro),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
            }
            itemsIndexed(entries, key = { _, entry -> entry.name }) { index, entry ->
                LicenseRow(
                    entry = entry,
                    expanded = index in expanded,
                    onToggle = { expanded = if (index in expanded) expanded - index else expanded + index },
                    onReadText = { openText = it },
                )
                HorizontalDivider(color = colors.outlineVariant)
            }
        }
    }
    openText?.let { text -> LicenceTextSheet(text = text, onDismiss = { openText = null }) }
}

@Composable
private fun LicenseRow(
    entry: LicenseEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
    onReadText: (LicenceText) -> Unit,
) {
    val colors = NexaTheme.colors
    val licence = stringResource(entry.licence)
    val clickLabel = stringResource(if (expanded) R.string.licenses_collapse else R.string.licenses_expand)
    val state = stringResource(if (expanded) R.string.licenses_state_expanded else R.string.licenses_state_collapsed)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NexaTheme.dimens.minTouch)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(entry.name), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(
                    text = stringResource(R.string.licenses_licence_label, licence),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
            }
            NexaIcon(
                icon = NexaIcons.ExpandMore,
                contentDescription = null,
                modifier = Modifier.rotate(if (expanded) 180f else 0f),
                tint = colors.onSurfaceMuted,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(entry.description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
                entry.copyright?.let { LicenseLink(stringResource(it)) }
                entry.texts.forEach { text ->
                    NexaButton(
                        text = stringResource(R.string.licenses_read_text, stringResource(text.title)),
                        onClick = { onReadText(text) },
                        variant = NexaButtonVariant.Text,
                    )
                }
                entry.licenseUrls.forEach { url -> LicenseLink(stringResource(R.string.licenses_text_label, url)) }
                entry.sourceUrls.forEach { url -> LicenseLink(stringResource(R.string.licenses_source_label, url)) }
            }
        }
    }
}

/** A notice or address, shown as text: NEXA works offline and opens no browser here. */
@Composable
private fun LicenseLink(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = NexaTheme.colors.onSurfaceMuted)
}

@NexaPreviews
@Composable
private fun LicensesScreenPreview() {
    NexaTheme(reducedMotion = true) {
        LicensesScreen(onBack = {})
    }
}
