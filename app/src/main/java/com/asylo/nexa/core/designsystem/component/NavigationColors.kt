// NavigationColors - Item colours and icon choice for the NavigationSuiteScaffold tabs.
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationItemColors
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItemColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** A tab icon pair: outline (FILL=0) when unselected, filled (FILL=1) when selected. */
@Immutable
data class NexaNavIcon(@param:DrawableRes val outline: Int, @param:DrawableRes val filled: Int) {
    @DrawableRes
    fun forState(selected: Boolean): Int = if (selected) filled else outline
}

/**
 * Navigation suite item colours: indicator `secondaryContainer`, selected icon and label
 * OnSurface (use the FILL=1 icon via [NexaNavIcon]), unselected muted with the outline icon.
 */
@Composable
fun nexaNavigationSuiteItemColors(): NavigationSuiteItemColors {
    val c = NexaTheme.colors
    val indicator = MaterialTheme.colorScheme.secondaryContainer
    return NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = c.onSurface,
            selectedTextColor = c.onSurface,
            indicatorColor = indicator,
            unselectedIconColor = c.onSurfaceMuted,
            unselectedTextColor = c.onSurfaceMuted,
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = c.onSurface,
            selectedTextColor = c.onSurface,
            indicatorColor = indicator,
            unselectedIconColor = c.onSurfaceMuted,
            unselectedTextColor = c.onSurfaceMuted,
        ),
        navigationDrawerItemColors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = indicator,
            selectedIconColor = c.onSurface,
            selectedTextColor = c.onSurface,
            unselectedIconColor = c.onSurfaceMuted,
            unselectedTextColor = c.onSurfaceMuted,
        ),
    )
}

/**
 * Item colours for the Material 3 Expressive navigation items (`NavigationSuiteItem` /
 * short navigation bar): same roles as [nexaNavigationSuiteItemColors].
 */
@Composable
fun nexaNavigationItemColors(): NavigationItemColors {
    val c = NexaTheme.colors
    return ShortNavigationBarItemDefaults.colors(
        selectedIconColor = c.onSurface,
        selectedTextColorTopIconPosition = c.onSurface,
        selectedTextColorStartIconPosition = c.onSurface,
        selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedIconColor = c.onSurfaceMuted,
        unselectedTextColor = c.onSurfaceMuted,
    )
}

@NexaPreviews
@Composable
private fun NavigationColorsPreview() {
    val tabs = listOf(
        "Chats" to NexaNavIcon(NexaIcons.Forum, NexaIcons.ForumFill),
        "Nearby" to NexaNavIcon(NexaIcons.Radar, NexaIcons.RadarFill),
        "You" to NexaNavIcon(NexaIcons.Fingerprint, NexaIcons.FingerprintFill),
    )
    NexaPreviewMatrix {
        val colors = nexaNavigationSuiteItemColors().navigationBarItemColors
        NavigationBar(containerColor = NexaTheme.colors.surface) {
            tabs.forEachIndexed { index, (label, icon) ->
                NavigationBarItem(
                    selected = index == 0,
                    onClick = {},
                    icon = { NexaIcon(icon.forState(index == 0), contentDescription = null) },
                    label = { Text(label) },
                    colors = colors,
                )
            }
        }
    }
}
