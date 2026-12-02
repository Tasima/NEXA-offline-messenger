// SensitiveClipboard - Copies text with the "sensitive" clip flag so previews hide it.
package com.asylo.nexa.core.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Copies [text] to the clipboard. When [sensitive] is true the clip carries
 * `ClipDescription.EXTRA_IS_SENSITIVE` (honoured from Android 13), so the system clipboard
 * preview and keyboards do not display it. Fingerprints and keys are always copied as sensitive.
 */
fun copyToClipboard(context: Context, label: String, text: String, sensitive: Boolean = true) {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(sensitiveExtraKey(), true)
        }
    }
    manager.setPrimaryClip(clip)
}

private fun sensitiveExtraKey(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ClipDescription.EXTRA_IS_SENSITIVE
    } else {
        // Same key; recognised by some pre-13 keyboards and clipboard managers.
        "android.content.extra.IS_SENSITIVE"
    }

/** Clipboard writer bound to the current context. */
fun interface SensitiveClipboard {
    fun copy(label: String, text: String)
}

/** Returns a [SensitiveClipboard] that always marks copies as sensitive. */
@Composable
fun rememberSensitiveClipboard(): SensitiveClipboard {
    val context = LocalContext.current
    return remember(context) {
        SensitiveClipboard { label, text -> copyToClipboard(context, label, text, sensitive = true) }
    }
}
