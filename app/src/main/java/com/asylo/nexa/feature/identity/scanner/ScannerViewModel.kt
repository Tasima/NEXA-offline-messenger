// ScannerViewModel - Interprets decoded QR text: NEXA device ID, not a NEXA code, or the own code.
package com.asylo.nexa.feature.identity.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.domain.util.QrPayload
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Each decoded code disarms the camera first (so one code is handled once), then:
 * - not a NEXA payload ([parseDeviceId] fails): "Not a NEXA code", re-armed after
 *   [resumeDelayMs];
 * - this phone's own device ID: "That's your own code", re-armed after [resumeDelayMs];
 * - otherwise [ScannerEvent.DeviceScanned] (the camera stays disarmed; the shell moves on).
 *
 * The decoded text and the device ID are never logged.
 */
class ScannerViewModel(
    deviceId: () -> String,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val resumeDelayMs: Long = RESUME_DELAY_MS,
) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()

    private val eventChannel = Channel<ScannerEvent>(Channel.BUFFERED)
    val events: Flow<ScannerEvent> = eventChannel.receiveAsFlow()

    private val ownId = viewModelScope.async(ioDispatcher) { runCatching { deviceId() }.getOrNull() }
    private var resumeJob: Job? = null

    fun onAction(action: ScannerAction) {
        when (action) {
            is ScannerAction.Decoded -> onDecoded(action.raw)
            ScannerAction.ToggleTorch -> _state.update { it.copy(torchOn = !it.torchOn) }
        }
    }

    private fun onDecoded(raw: String?) {
        if (!_state.value.armed) return
        _state.update { it.copy(armed = false) }
        viewModelScope.launch {
            val id = parseDeviceId(raw)
            val own = ownId.await()
            when {
                id == null -> pause(ScanStatus.NotNexa)
                own != null && id.equals(own, ignoreCase = true) -> pause(ScanStatus.OwnCode)
                else -> eventChannel.send(ScannerEvent.DeviceScanned(id))
            }
        }
    }

    private fun pause(status: ScanStatus) {
        _state.update { it.copy(status = status, armed = false) }
        resumeJob?.cancel()
        resumeJob = viewModelScope.launch {
            delay(resumeDelayMs)
            _state.update { it.copy(status = ScanStatus.Aiming, armed = true) }
        }
    }

    companion object {
        const val RESUME_DELAY_MS = 2_000L

        /** Device IDs are UUIDs; older builds used other hex/dash IDs. Never URLs or free text. */
        private val DEVICE_ID_CHARS = Regex("^[A-Za-z0-9-]{8,64}$")

        /**
         * [QrPayload.parse], narrowed to text that can be a device ID.
         *
         * TODO(P5-merge): QrPayload.parse accepts any text of 16+ characters (a URL, a Wi-Fi code) as
         *  a device ID, so this guard exists here. Move it into core/domain/util/QrPayload (require
         *  `^[A-Za-z0-9-]{8,64}$` after trimming) and drop this wrapper.
         */
        fun parseDeviceId(raw: String?): String? = QrPayload.parse(raw)?.takeIf { DEVICE_ID_CHARS.matches(it) }
    }
}
