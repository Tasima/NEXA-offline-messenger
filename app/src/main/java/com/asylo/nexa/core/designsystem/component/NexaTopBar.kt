// NexaTopBar - Screen top app bar: headlineMedium title, optional (mono) subtitle, nav icon.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** The leading navigation affordance of a [NexaTopBar]. */
enum class NexaTopBarNavigation { Back, Close, None }

/**
 * NEXA top bar on the Black background.
 *
 * The shell consumes the status-bar inset when the GlobalStatusBar is visible, so the default
 * [windowInsets] resolve correctly either way (F14).
 *
 * @param subtitleMono render the subtitle in the monospace subtitle style (fingerprints).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMono: Boolean = false,
    navigation: NexaTopBarNavigation = NexaTopBarNavigation.Back,
    onNavigate: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    val colors = NexaTheme.colors
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = if (subtitleMono) {
                            NexaTheme.textStyles.monoSubtitle
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        color = colors.onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        modifier = modifier,
        navigationIcon = {
            when (navigation) {
                NexaTopBarNavigation.Back -> IconButton(onClick = onNavigate) {
                    NexaIcon(NexaIcons.ArrowBack, stringResource(R.string.common_back))
                }
                NexaTopBarNavigation.Close -> IconButton(onClick = onNavigate) {
                    NexaIcon(NexaIcons.Close, stringResource(R.string.common_close))
                }
                NexaTopBarNavigation.None -> Unit
            }
        },
        actions = actions,
        windowInsets = windowInsets,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.background,
            scrolledContainerColor = colors.surface,
            navigationIconContentColor = colors.onSurface,
            titleContentColor = colors.onSurface,
            actionIconContentColor = colors.onSurface,
        ),
        scrollBehavior = scrollBehavior,
    )
}

@NexaPreviews
@Composable
private fun NexaTopBarPreview() {
    NexaPreviewMatrix {
        NexaTopBar(title = "Settings")
        NexaTopBar(
            title = "Amara",
            subtitle = "7F3A 91C2 0BD4 E815",
            subtitleMono = true,
            actions = {
                IconButton(onClick = {}) {
                    NexaIcon(NexaIcons.MoreVert, stringResource(R.string.common_more))
                }
            },
        )
        NexaTopBar(title = "Scan", navigation = NexaTopBarNavigation.Close)
    }
}
