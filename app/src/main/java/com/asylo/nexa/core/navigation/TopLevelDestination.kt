// TopLevelDestination - The three bottom-navigation tabs and their root routes.
package com.asylo.nexa.core.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcons

/**
 * Tabs in display order. Each owns its own back stack whose root is [root]. [Chats] is the start
 * tab: Back from the root of any other tab returns to it, and Back from its root exits.
 *
 * @property icon outline (FILL=0) glyph shown when the tab is not selected.
 * @property selectedIcon filled (FILL=1) glyph shown when the tab is selected.
 */
enum class TopLevelDestination(
    val root: NexaRoute,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    @param:StringRes val label: Int,
) {
    Chats(NexaRoute.Conversations, NexaIcons.Forum, NexaIcons.ForumFill, R.string.nav_tab_chats),
    Nearby(NexaRoute.Nearby, NexaIcons.Radar, NexaIcons.RadarFill, R.string.nav_tab_nearby),
    You(NexaRoute.You, NexaIcons.Fingerprint, NexaIcons.FingerprintFill, R.string.nav_tab_you),
    ;

    companion object {
        /** The tab the app opens on and that Back from other tab roots returns to. */
        val Start: TopLevelDestination = Chats

        /** The tab whose root is [route], or null when [route] is not a tab root. */
        fun forRoot(route: NexaRoute): TopLevelDestination? = entries.firstOrNull { it.root == route }
    }
}
