// AndroidDeviceStatusRepository - Battery, power-saving, Bluetooth, Wi-Fi and location state.
package com.asylo.nexa.data.device

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/**
 * One non-exported receiver for every source, active only while someone collects (5 s grace).
 * Radio and location state go beyond the battery/power scope of decision 6 (flagged in the report).
 * Any value this app may not read becomes null ("unknown") instead of crashing.
 */
class AndroidDeviceStatusRepository(
    context: Context,
    scope: CoroutineScope,
) : DeviceStatusRepository {

    private val appContext = context.applicationContext

    @Volatile private var lastBattery: Intent? = null

    override val status: StateFlow<DeviceStatus> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(snapshot(intent.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }))
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        // ACTION_BATTERY_CHANGED is sticky: registering returns the current battery intent.
        val sticky = ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(snapshot(sticky))
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), snapshot(null))

    private fun snapshot(batteryIntent: Intent?): DeviceStatus {
        val battery = batteryIntent ?: lastBattery ?: readStickyBattery()
        if (battery != null) lastBattery = battery
        return DeviceStatus(
            batteryPercent = battery?.let(::batteryPercent),
            isCharging = battery?.let(::isCharging) ?: false,
            isPowerSaveMode = safe { appContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode } ?: false,
            bluetoothEnabled = safe { appContext.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled },
            wifiEnabled = safe { appContext.getSystemService(WifiManager::class.java)?.isWifiEnabled },
            locationEnabled = safe {
                appContext.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled)
            },
        )
    }

    private fun readStickyBattery(): Intent? = safe {
        ContextCompat.registerReceiver(
            appContext,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun batteryPercent(intent: Intent): Int? {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) (level * 100) / scale else null
    }

    private fun isCharging(intent: Intent): Boolean {
        val state = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return state == BatteryManager.BATTERY_STATUS_CHARGING || state == BatteryManager.BATTERY_STATUS_FULL
    }

    private inline fun <T> safe(block: () -> T?): T? = try {
        block()
    } catch (_: SecurityException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
