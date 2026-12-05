// SystemPanels - Opens the Android settings screens that Nearby and Connectivity & power link to.
package com.asylo.nexa.feature.controlpanel

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** System screens NEXA can send the user to. NEXA never toggles a radio itself. */
enum class SystemPanel { Bluetooth, Wifi, Location, BatteryOptimization }

/**
 * The settings intent for [panel]: Wi-Fi opens the in-app panel on API 29+, battery optimisation
 * opens the list of apps (no direct "ignore optimisations" request, which needs a special
 * permission).
 */
fun systemPanelIntent(panel: SystemPanel): Intent = when (panel) {
    SystemPanel.Bluetooth -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    SystemPanel.Wifi -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(Settings.Panel.ACTION_WIFI)
    } else {
        Intent(Settings.ACTION_WIFI_SETTINGS)
    }
    SystemPanel.Location -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    SystemPanel.BatteryOptimization -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}

/** Starts [panel], falling back to the main Settings screen when a device lacks it. */
fun openSystemPanel(context: Context, panel: SystemPanel) {
    val intent = systemPanelIntent(panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // No settings app at all (some test devices): nothing sensible left to open.
        }
    }
}

/** A context-bound opener for route composables. */
@Composable
fun rememberSystemPanelOpener(): (SystemPanel) -> Unit {
    val context = LocalContext.current
    return remember(context) { { panel -> openSystemPanel(context, panel) } }
}

/** Whether Nearby discovery needs the location provider switched on (API 30 and below). */
val locationProviderRequired: Boolean
    get() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R
