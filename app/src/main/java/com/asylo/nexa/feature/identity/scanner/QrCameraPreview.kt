// QrCameraPreview - zxing DecoratedBarcodeView in Compose: QR only, single decode, lifecycle-bound camera.
package com.asylo.nexa.feature.identity.scanner

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

/**
 * Camera preview that decodes one QR code each time [armed] becomes true and hands its text to
 * [onDecoded]. The library's own viewfinder and status text are hidden (the screen draws its own
 * scrim and brackets).
 *
 * Privacy: no frame is ever read or saved (the result's bitmap is never touched, and there is no
 * `CaptureManager`, which is what writes barcode images to the cache), there is no beep, and
 * nothing here logs. The camera opens on resume and is released on pause and on dispose.
 */
@Composable
fun QrCameraPreview(
    armed: Boolean,
    torchOn: Boolean,
    onDecoded: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnDecoded by rememberUpdatedState(onDecoded)
    val view = remember(context) {
        DecoratedBarcodeView(context).apply {
            decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
            viewFinder.visibility = View.GONE
            statusView.visibility = View.GONE
        }
    }

    DisposableEffect(lifecycleOwner, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.resume()
                Lifecycle.Event.ON_PAUSE -> view.pause()
                else -> Unit
            }
        }
        // addObserver replays the current state, so an already-resumed screen opens the camera.
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view.pause()
        }
    }

    LaunchedEffect(view, armed) {
        if (armed) view.decodeSingle { result -> currentOnDecoded(result.text) }
    }

    LaunchedEffect(view, torchOn) {
        if (torchOn) view.setTorchOn() else view.setTorchOff()
    }

    AndroidView(factory = { view }, modifier = modifier)
}
