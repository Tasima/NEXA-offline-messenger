// LicenceTextSheet - Bottom sheet with the full text of one licence from res/raw.
package com.asylo.nexa.feature.about

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Test tag of the scrolling licence text. */
internal const val LICENCE_TEXT_TAG = "licence_text"

/**
 * The full [text], read off the main thread and shown one paragraph per item so the longest
 * licence texts stay cheap to lay out. No route of its own: it opens over Licences, like the protection
 * sheet over About.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LicenceTextSheet(text: LicenceText, onDismiss: () -> Unit) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    val context = LocalContext.current
    val paragraphs by produceState<List<String>?>(initialValue = null, text) {
        value = withContext(Dispatchers.IO) { context.readLicenceParagraphs(text) }
    }
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(text.title),
            modifier = Modifier
                .padding(horizontal = dimens.spaceXl, vertical = dimens.spaceS)
                .semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag(LICENCE_TEXT_TAG),
            contentPadding = PaddingValues(horizontal = dimens.spaceXl, vertical = dimens.spaceS),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
        ) {
            val loaded = paragraphs
            if (loaded == null) {
                item {
                    Text(
                        text = stringResource(R.string.common_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceMuted,
                    )
                }
            } else {
                items(loaded) { paragraph ->
                    Text(text = paragraph, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                }
            }
        }
    }
}

internal fun Context.readLicenceParagraphs(text: LicenceText): List<String> =
    licenceParagraphs(resources.openRawResource(text.raw).bufferedReader().use { it.readText() })

/**
 * Splits a plain-text licence into paragraphs at blank lines and rejoins each paragraph's
 * hard-wrapped lines, so the text reflows on narrow screens. Rule lines (`----`, `====`) under
 * headings are dropped; the words are unchanged.
 */
internal fun licenceParagraphs(text: String): List<String> =
    text.replace("\r\n", "\n")
        .split(Regex("\n[ \t]*\n"))
        .map { paragraph ->
            paragraph.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.all { c -> c == '-' || c == '=' } }
                .joinToString(" ")
        }
        .filter { it.isNotEmpty() }
