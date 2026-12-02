// QrShare - Shares the own QR code as a PNG through the app's FileProvider (no storage permission).
package com.asylo.nexa.feature.identity

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import com.asylo.nexa.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Writes [qr] to `cacheDir/images/nexa_qr_code.png` (the FileProvider `shared_images` path, which
 * sign-out clears) and opens the system share sheet. Returns false when the file couldn't be
 * written or no app can receive it. Never called in Ghost mode (the caller hides Share).
 */
suspend fun shareQrImage(context: Context, qr: ImageBitmap): Boolean {
    val uri = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
            val file = File(dir, SHARE_FILE)
            file.outputStream().use { qr.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    } ?: return false
    val send = Intent(Intent.ACTION_SEND).apply {
        type = MIME_PNG
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.identity_you_share_text))
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.identity_you_share_title))
    return try {
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private const val SHARE_DIR = "images"
private const val SHARE_FILE = "nexa_qr_code.png"
private const val MIME_PNG = "image/png"
private const val PNG_QUALITY = 100
