// IdentityImages - Off-main QR rendering, avatar decoding and picked-photo processing for identity screens.
package com.asylo.nexa.feature.identity

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** A picked photo after the privacy pipeline: [jpeg] is what gets stored, [preview] what is shown. */
class ProcessedPhoto(val jpeg: ByteArray, val preview: ImageBitmap)

/**
 * Image work for the identity screens. ViewModels take this interface (tests pass a fake), so they
 * never touch a Context. Every function runs off the main thread and returns null on failure.
 * Returned bitmaps are never recycled by this code: they may still be on screen.
 */
interface IdentityImages {
    /** QR code of [content] with dark modules on a #E8E8EC quiet zone. */
    suspend fun qrCode(content: String): ImageBitmap?

    /** Decodes a stored profile photo, downsampled to about [targetPx] on its shorter side. */
    suspend fun avatar(bytes: ByteArray, targetPx: Int = AVATAR_PX): ImageBitmap?

    /** Decodes a PhotoPicker result ([uri] as a string), centre-crops it to 256² and encodes JPEG 80. */
    suspend fun processPickedPhoto(uri: String): ProcessedPhoto?

    companion object {
        const val AVATAR_PX = 256
        const val QR_PX = 512
        const val PHOTO_PX = 256
        const val PHOTO_JPEG_QUALITY = 80

        /** Light modules: OnSurface #E8E8EC, so the code doesn't glare on the black UI. */
        const val QR_LIGHT = 0xFFE8E8EC.toInt()
        const val QR_DARK = 0xFF000000.toInt()
    }
}

/**
 * Production [IdentityImages]: QR via [QRCodeGenerator], decoding with ImageDecoder on API 28+
 * (which applies EXIF orientation) and BitmapFactory with `inSampleSize` below, where the EXIF
 * orientation (read with androidx ExifInterface) is applied afterwards.
 */
class AndroidIdentityImages(private val contentResolver: ContentResolver) : IdentityImages {

    override suspend fun qrCode(content: String): ImageBitmap? = withContext(Dispatchers.Default) {
        val size = IdentityImages.QR_PX
        val bitmap = QRCodeGenerator().generateQRCodeBitmapFromString(content, size, size)
            ?: return@withContext null
        runCatching { recolourQr(bitmap) }.getOrNull()?.asImageBitmap()
    }

    override suspend fun avatar(bytes: ByteArray, targetPx: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        }.getOrNull()
    }

    override suspend fun processPickedPhoto(uri: String): ProcessedPhoto? = withContext(Dispatchers.Default) {
        runCatching {
            val decoded = decodeSampled(uri.toUri(), IdentityImages.PHOTO_PX) ?: return@runCatching null
            val square = centreCropSquare(decoded, IdentityImages.PHOTO_PX)
            if (square !== decoded) decoded.recycle()
            val jpeg = ByteArrayOutputStream().use { out ->
                square.compress(Bitmap.CompressFormat.JPEG, IdentityImages.PHOTO_JPEG_QUALITY, out)
                out.toByteArray()
            }
            ProcessedPhoto(jpeg = jpeg, preview = square.asImageBitmap())
        }.getOrNull()
    }

    private fun decodeSampled(uri: Uri, targetPx: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampleSizeFor(info.size.width, info.size.height, targetPx))
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
            }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?.upright(exifOrientation(uri))
        }

    /** The EXIF orientation tag of [uri], or normal when it has none or can't be read. */
    private fun exifOrientation(uri: Uri): Int = runCatching {
        contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    /** This bitmap as it should be shown for EXIF [orientation]; recycles this one when it makes a new one. */
    private fun Bitmap.upright(orientation: Int): Bitmap {
        val transform = exifTransform(orientation) ?: return this
        val matrix = Matrix().apply {
            setRotate(transform.degrees.toFloat())
            if (transform.mirror) postScale(-1f, 1f)
        }
        val turned = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
        if (turned !== this) recycle()
        return turned
    }

    private fun centreCropSquare(source: Bitmap, sizePx: Int): Bitmap {
        val side = minOf(source.width, source.height)
        val cropped = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        val scaled = cropped.scale(sizePx, sizePx, filter = true)
        if (cropped !== scaled && cropped !== source) cropped.recycle()
        return scaled
    }

    private fun recolourQr(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            pixels[i] = qrPixel(pixels[i])
        }
        val out = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        if (out !== source) source.recycle()
        return out
    }
}

/** Dark stays dark; everything else becomes the #E8E8EC quiet-zone colour. Pure. */
internal fun qrPixel(argb: Int): Int {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return if (r + g + b < LIGHTNESS_THRESHOLD) IdentityImages.QR_DARK else IdentityImages.QR_LIGHT
}

/** Turns a stored image upright: rotate clockwise by [degrees], then (if [mirror]) flip left to right. */
internal data class ExifTransform(val degrees: Int, val mirror: Boolean = false)

/**
 * The [ExifTransform] for an EXIF orientation tag, or null when the image is already upright
 * (normal, undefined or an unknown value). Pure.
 */
internal fun exifTransform(orientation: Int): ExifTransform? = when (orientation) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(degrees = 0, mirror = true)
    ExifInterface.ORIENTATION_ROTATE_180 -> ExifTransform(degrees = 180)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> ExifTransform(degrees = 180, mirror = true)
    ExifInterface.ORIENTATION_TRANSPOSE -> ExifTransform(degrees = 90, mirror = true)
    ExifInterface.ORIENTATION_ROTATE_90 -> ExifTransform(degrees = 90)
    ExifInterface.ORIENTATION_TRANSVERSE -> ExifTransform(degrees = 270, mirror = true)
    ExifInterface.ORIENTATION_ROTATE_270 -> ExifTransform(degrees = 270)
    else -> null
}

/** Largest power-of-two sample size that keeps the shorter side at or above [targetPx]. Pure. */
internal fun sampleSizeFor(width: Int, height: Int, targetPx: Int): Int {
    var sample = 1
    val shorter = minOf(width, height)
    if (shorter <= 0 || targetPx <= 0) return sample
    while (shorter / (sample * 2) >= targetPx) sample *= 2
    return sample
}

private const val LIGHTNESS_THRESHOLD = 3 * 128
