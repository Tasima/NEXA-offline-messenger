// DeviceStatus - Battery, power-saving and radio state of this phone.
package com.asylo.nexa.core.domain.model

/** Null fields mean "unknown" (not readable on this device or missing permission). */
data class DeviceStatus(
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val bluetoothEnabled: Boolean? = null,
    val wifiEnabled: Boolean? = null,
    val locationEnabled: Boolean? = null,
)
