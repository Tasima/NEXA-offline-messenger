// GlobalStatusBar - Always-visible power / connectivity / last-contact strip; one merged a11y node.
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaDimens
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Test tag of the bar's single merged, clickable node. */
const val GLOBAL_STATUS_BAR_TAG = "nexa_global_status_bar"

/** Minimum bar height for [fontScale]: 40dp, growing to the 48dp touch target at >= 1.3. */
fun statusBarHeight(fontScale: Float, dimens: NexaDimens): Dp =
    if (statusBarGrows(fontScale)) dimens.minTouch else dimens.statusBarMinHeight

/** The single sentence TalkBack reads for the whole bar. */
@Composable
fun statusBarDescription(state: StatusBarState, nowMillis: Long): String = listOf(
    powerDescription(state.power, state.ghost),
    connectivityDescription(state.bluetooth, state.wifi, state.tor, state.connectedCount, state.override),
    stringResource(impactDescriptionRes(state.impact)),
    lastContactDescription(state.lastContactAt, state.connectedCount, nowMillis),
).joinToString(", ")

/**
 * Global status bar shown above every signed-in screen.
 *
 * - Consumes the system status-bar inset, then a row of at least 40dp on Surface (48dp at font
 *   scale >= 1.3), `SpaceBetween`, 12dp horizontal padding.
 * - Left: [PowerProfileIndicator] (its label takes `weight(1f, fill = false)`). Centre:
 *   [ConnectivityIndicators]. Right: [BatteryImpactIndicator] + [LastContactLabel].
 * - At font scale >= 1.5 the two text labels are hidden visually; the description keeps them.
 * - Accessibility: one merged node with role Button, click label "Open connectivity and
 *   power", and a one-sentence description of everything. A separate polite live region
 *   speaks only connected-count changes.
 * - 40dp is below 48dp; accepted because the bar is full width and You -> Connectivity & power
 *   is a second route.
 *
 * @param nowMillis wall-clock time for the last-contact label (use `rememberNow()`).
 */
@Composable
fun GlobalStatusBar(
    state: StatusBarState,
    nowMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val showLabels = statusLabelsVisible(fontScale)
    val description = statusBarDescription(state, nowMillis)
    val openLabel = stringResource(R.string.status_open_control_panel)
    val countAnnouncement = if (showConnectedCount(state.connectedCount)) {
        pluralStringResource(R.plurals.status_peers_connected, state.connectedCount, state.connectedCount)
    } else {
        stringResource(R.string.status_no_peers_connected)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .nexaFocusRing(RectangleShape)
                .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {
                    contentDescription = description
                    testTag = GLOBAL_STATUS_BAR_TAG
                }
                .heightIn(min = statusBarHeight(fontScale, NexaTheme.dimens))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PowerProfileIndicator(
                state = state.power,
                ghost = state.ghost,
                showLabel = showLabels,
                modifier = Modifier.weight(1f, fill = false),
            )
            ConnectivityIndicators(
                bt = state.bluetooth,
                wifi = state.wifi,
                tor = state.tor,
                connectedCount = state.connectedCount,
                override = state.override,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BatteryImpactIndicator(state.impact)
                LastContactLabel(
                    lastContactAt = state.lastContactAt,
                    connectedCount = state.connectedCount,
                    now = nowMillis,
                    showLabel = showLabels,
                )
            }
        }
        // Hidden polite live region: announces only connected-count changes.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(1.dp)
                .clearAndSetSemantics {
                    contentDescription = countAnnouncement
                    liveRegion = LiveRegionMode.Polite
                },
        )
    }
}

private const val PREVIEW_NOW = 1_700_000_000_000L

@NexaPreviews
@Composable
private fun GlobalStatusBarPreview() {
    NexaPreviewMatrix {
        GlobalStatusBar(
            state = StatusBarState(
                power = PowerUi.Low(14),
                ghost = NexaTheme.colors.isGhost,
                bluetooth = LinkState.Active,
                wifi = LinkState.Idle,
                connectedCount = 2,
                impact = BatteryImpact.Moderate,
                lastContactAt = PREVIEW_NOW,
            ),
            nowMillis = PREVIEW_NOW,
            onClick = {},
        )
        GlobalStatusBar(
            state = StatusBarState(
                power = PowerUi.Charging,
                override = ConnectivityOverride.MeshOff,
                impact = BatteryImpact.Low,
                lastContactAt = PREVIEW_NOW - 2 * 3_600_000L,
            ),
            nowMillis = PREVIEW_NOW,
            onClick = {},
        )
    }
}
