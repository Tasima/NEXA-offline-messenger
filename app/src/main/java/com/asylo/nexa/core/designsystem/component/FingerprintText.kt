// FingerprintText - Grouped monospace key fingerprint, read aloud group by group, copyable.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.rememberSensitiveClipboard

/** A key fingerprint as upper-case hex (64 chars for SHA-256). UI model; never a ByteArray. */
@Immutable
data class FingerprintUi(val hex: String)

/** How much of the fingerprint to show: Short 16 hex, Verify 32 hex, Full 64 hex. */
enum class FingerprintForm(val groupCount: Int) { Short(4), Verify(8), Full(16) }

/** Inline = one wrapping line; Grid = rows of four groups (Verify 2x4, Full 4x4). */
enum class FingerprintLayout { Inline, Grid }

/** Groups of four hex characters for [form]. Pure; used by the UI and tests. */
fun fingerprintGroups(hex: String, form: FingerprintForm): List<String> =
    hex.uppercase().filter { !it.isWhitespace() }.chunked(GROUP_SIZE).take(form.groupCount)

/** Spoken form: each character separated by a space, groups separated by commas ("7 F 3 A, 9 1 C 2"). */
fun fingerprintSpoken(groups: List<String>): String =
    groups.joinToString(", ") { group -> group.toList().joinToString(" ") }

private const val GROUP_SIZE = 4
private const val GROUPS_PER_ROW = 4
private const val THIN_SPACE = " "

/**
 * Monospace fingerprint. Groups are separated by thin spaces. TalkBack reads the groups one
 * character at a time ("7 F 3 A, 9 1 C 2, ..."). When [onCopy] is set, a visible 48dp copy
 * button and a "Copy fingerprint" custom action copy the shown groups to the clipboard marked
 * sensitive, then call [onCopy] (for example to show a snackbar).
 */
@Composable
fun FingerprintText(
    fp: FingerprintUi,
    modifier: Modifier = Modifier,
    form: FingerprintForm = FingerprintForm.Short,
    layout: FingerprintLayout = FingerprintLayout.Inline,
    color: Color = NexaTheme.colors.onSurface,
    onCopy: (() -> Unit)? = null,
) {
    val groups = fingerprintGroups(fp.hex, form)
    val spoken = stringResource(R.string.identity_fingerprint_spoken, fingerprintSpoken(groups))
    val copyLabel = stringResource(R.string.identity_fingerprint_copy)
    val clipLabel = stringResource(R.string.identity_fingerprint_label)
    val clipboard = rememberSensitiveClipboard()
    val copy: (() -> Unit)? = onCopy?.let { callback ->
        {
            clipboard.copy(clipLabel, groups.joinToString(" "))
            callback()
        }
    }
    val style = when (form) {
        FingerprintForm.Verify -> NexaTheme.textStyles.monoVerify
        else -> NexaTheme.textStyles.mono
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            if (copy != null) {
                customActions = listOf(CustomAccessibilityAction(copyLabel) { copy(); true })
            }
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FingerprintGroups(
            groups = groups,
            layout = layout,
            style = style,
            color = color,
            modifier = Modifier
                .weight(1f, fill = false)
                .clearAndSetSemantics { contentDescription = spoken },
        )
        if (copy != null) {
            IconButton(onClick = copy) {
                NexaIcon(NexaIcons.ContentCopy, copyLabel, tint = NexaTheme.colors.onSurfaceMuted, size = 20.dp)
            }
        }
    }
}

@Composable
private fun FingerprintGroups(
    groups: List<String>,
    layout: FingerprintLayout,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    when (layout) {
        FingerprintLayout.Inline -> Text(
            text = groups.joinToString(THIN_SPACE),
            modifier = modifier,
            style = style,
            color = color,
        )
        FingerprintLayout.Grid -> Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.chunked(GROUPS_PER_ROW).forEach { row ->
                Text(text = row.joinToString(THIN_SPACE + THIN_SPACE), style = style, color = color)
            }
        }
    }
}

private val PreviewFingerprint =
    FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158")

@NexaPreviews
@Composable
private fun FingerprintTextPreview() {
    NexaPreviewMatrix {
        FingerprintText(PreviewFingerprint, color = NexaTheme.colors.onSurfaceMuted)
        FingerprintText(PreviewFingerprint, form = FingerprintForm.Verify, layout = FingerprintLayout.Grid, onCopy = {})
        FingerprintText(PreviewFingerprint, form = FingerprintForm.Full, layout = FingerprintLayout.Grid, onCopy = {})
    }
}
