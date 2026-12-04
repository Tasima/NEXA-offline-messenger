// StatusBarModels - UI-only state for the GlobalStatusBar (mapped from domain by the shell).
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.compose.runtime.Immutable

/**
 * State of one radio link as the status bar shows it. [Unavailable] is used for transports that
 * do not exist in this build (Tor).
 */
enum class LinkState { Off, Idle, Active, Unavailable }

/**
 * Replaces the radio glyphs: [NoAccess] and [MeshOff] when the mesh cannot run (Warning),
 * [RelayPaused] when Android stopped the relay until a restart (Warning), [MeshStarting] while the
 * radios are being started and haven't confirmed yet (muted, not a warning).
 */
enum class ConnectivityOverride { NoAccess, MeshOff, RelayPaused, MeshStarting }

/** Only a mesh that can't run is a warning; starting is a normal, transient state. */
fun ConnectivityOverride.isWarning(): Boolean = this != ConnectivityOverride.MeshStarting

/** Estimated battery impact of the mesh, shape-coded (hollow / half / filled). */
enum class BatteryImpact { Low, Moderate, High }

/**
 * Power profile for the left slot. Thresholds are applied by the shell's `StatusBarMapper`:
 * [Low] at 20% or less on battery, [Critical] at 10% or less. Charging wins over everything.
 */
@Immutable
sealed interface PowerUi {
    data object Charging : PowerUi
    data object Saver : PowerUi
    data class Low(val percent: Int) : PowerUi
    data class Critical(val percent: Int) : PowerUi
    data object Normal : PowerUi
}

/**
 * Everything the [GlobalStatusBar] renders. Built by the shell from domain flows; the design
 * system never imports `core/domain`.
 *
 * @property lastContactAt epoch millis of the last contact with any peer, or null if none.
 */
@Immutable
data class StatusBarState(
    val power: PowerUi = PowerUi.Normal,
    val ghost: Boolean = false,
    val bluetooth: LinkState = LinkState.Off,
    val wifi: LinkState = LinkState.Off,
    val tor: LinkState = LinkState.Unavailable,
    val connectedCount: Int = 0,
    val override: ConnectivityOverride? = null,
    val impact: BatteryImpact = BatteryImpact.Low,
    val lastContactAt: Long? = null,
)

/** Font scale at which the status-bar text labels are hidden visually (kept in semantics). */
const val STATUS_LABELS_HIDDEN_FONT_SCALE = 1.5f

/** Font scale at which the bar grows from 40dp to the 48dp touch target. */
const val STATUS_BAR_GROW_FONT_SCALE = 1.3f

/** Whether the visible text labels are shown at [fontScale]. Pure; tested. */
fun statusLabelsVisible(fontScale: Float): Boolean = fontScale < STATUS_LABELS_HIDDEN_FONT_SCALE

/** Whether the bar grows to the 48dp touch target at [fontScale]. Pure; tested. */
fun statusBarGrows(fontScale: Float): Boolean = fontScale >= STATUS_BAR_GROW_FONT_SCALE
