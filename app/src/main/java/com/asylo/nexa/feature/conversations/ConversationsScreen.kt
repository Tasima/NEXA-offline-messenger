// ConversationsScreen - Stateless Chats tab: search, filter chips, mesh banner, rows, empty states, FAB.
package com.asylo.nexa.feature.conversations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.rememberNow
import kotlinx.coroutines.delay

/** Test tag on the Chats tab root (used by the shell tests). */
const val CONVERSATIONS_SCREEN_TAG = "conversations_screen"

/** Loading rows appear only when loading takes longer than this. */
private const val SKELETON_DELAY_MS = 300L

/** Navigation out of the Chats tab; the Route wires these to the shell's lambdas. */
class ConversationsNavigation(
    val onOpenChat: (String) -> Unit,
    val onOpenPeer: (String) -> Unit,
    val onOpenScanner: () -> Unit,
    val onOpenNearby: () -> Unit,
    val onOpenGroups: () -> Unit,
    val onFixPermissions: () -> Unit,
    val onTurnOnRadios: () -> Unit,
)

@Composable
fun ConversationsScreen(
    state: ConversationsUiState,
    query: TextFieldState,
    onAction: (ConversationsAction) -> Unit,
    navigation: ConversationsNavigation,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    listState: LazyListState = rememberLazyListState(),
) {
    val colors = NexaTheme.colors
    val now by rememberNow()
    val title = stringResource(R.string.conversations_title)
    // Back with a query clears it first; otherwise the shell's Back exits from the tab root.
    BackHandler(enabled = state.query.isNotEmpty()) { query.clearText() }
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val newChat = stringResource(R.string.conversations_new_chat)

    Scaffold(
        modifier = modifier
            .testTag(CONVERSATIONS_SCREEN_TAG)
            .semantics { paneTitle = title },
        containerColor = colors.background,
        contentColor = colors.onSurface,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ConversationsSearchField(query)
                ConversationFilterChips(
                    selected = state.filter,
                    onSelect = { onAction(ConversationsAction.SelectFilter(it)) },
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(newChat) },
                icon = { NexaIcon(NexaIcons.Add, contentDescription = null) },
                onClick = { onAction(ConversationsAction.OpenNewChat) },
                // The label must survive the collapsed (icon-only) state for TalkBack.
                modifier = Modifier.semantics { contentDescription = newChat },
                expanded = fabExpanded,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            )
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
    ) { padding ->
        ConversationsList(
            state = state,
            nowMillis = now,
            listState = listState,
            onAction = onAction,
            navigation = navigation,
            onClearQuery = { query.clearText() },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        )
    }

    state.newChat?.let { sheet ->
        val close = { onAction(ConversationsAction.DismissNewChat) }
        NewChatSheet(
            sheet = sheet,
            nowMillis = now,
            onDismiss = close,
            onScan = { close(); navigation.onOpenScanner() },
            onNearby = { close(); navigation.onOpenNearby() },
            onOpenChat = { peerId -> close(); navigation.onOpenChat(peerId) },
            onGroups = { close(); navigation.onOpenGroups() },
        )
    }
}

@Composable
private fun ConversationsList(
    state: ConversationsUiState,
    nowMillis: Long,
    listState: LazyListState,
    onAction: (ConversationsAction) -> Unit,
    navigation: ConversationsNavigation,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSkeleton by remember { mutableStateOf(false) }
    LaunchedEffect(state.isLoading) {
        showSkeleton = false
        if (state.isLoading) {
            delay(SKELETON_DELAY_MS)
            showSkeleton = true
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        // Room for the FAB over the last row.
        contentPadding = PaddingValues(bottom = 88.dp),
    ) {
        state.banner?.let { banner ->
            item(key = "mesh-banner") {
                MeshBannerCard(
                    banner = banner,
                    onAllow = navigation.onFixPermissions,
                    onTurnOn = navigation.onTurnOnRadios,
                    onOpenNearby = navigation.onOpenNearby,
                    onRestart = { onAction(ConversationsAction.RestartMesh) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        when {
            state.loadError -> item(key = "error") { LoadError(onRetry = { onAction(ConversationsAction.Retry) }) }
            state.isLoading -> if (showSkeleton) {
                item(key = "skeleton") { SkeletonRows() }
            }
            state.empty != null -> item(key = "empty") {
                EmptyContent(
                    empty = state.empty,
                    onFindNearby = navigation.onOpenNearby,
                    onScan = navigation.onOpenScanner,
                    onShowAll = { onAction(ConversationsAction.SelectFilter(ConversationFilter.All)) },
                    onClearQuery = onClearQuery,
                )
            }
            else -> items(state.rows, key = { it.peerId }) { row ->
                ConversationRow(
                    row = row,
                    nowMillis = nowMillis,
                    onOpenChat = { navigation.onOpenChat(row.peerId) },
                    onOpenPeer = { navigation.onOpenPeer(row.peerId) },
                )
            }
        }
    }
}

@Composable
private fun SkeletonRows() {
    val loading = stringResource(R.string.conversations_loading)
    Column(modifier = Modifier.semantics { contentDescription = loading }) {
        repeat(3) { ConversationSkeletonRow() }
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp)) {
        EmptyState(
            icon = NexaIcons.Error,
            title = stringResource(R.string.conversations_error_title),
            body = stringResource(R.string.conversations_error_body),
            action = {
                NexaButton(
                    text = stringResource(R.string.conversations_retry),
                    onClick = onRetry,
                    variant = NexaButtonVariant.Secondary,
                    leadingIcon = NexaIcons.Refresh,
                )
            },
        )
    }
}

@Composable
private fun EmptyContent(
    empty: ConversationsEmpty,
    onFindNearby: () -> Unit,
    onScan: () -> Unit,
    onShowAll: () -> Unit,
    onClearQuery: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp)) {
        when (empty) {
            ConversationsEmpty.NoConversations -> EmptyState(
                icon = NexaIcons.Forum,
                title = stringResource(R.string.conversations_empty_title),
                body = stringResource(R.string.conversations_empty_body),
                action = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexaButton(
                            text = stringResource(R.string.conversations_empty_find_nearby),
                            onClick = onFindNearby,
                            leadingIcon = NexaIcons.Radar,
                        )
                        NexaButton(
                            text = stringResource(R.string.conversations_empty_scan),
                            onClick = onScan,
                            variant = NexaButtonVariant.Secondary,
                            leadingIcon = NexaIcons.QrCodeScanner,
                        )
                    }
                },
            )
            is ConversationsEmpty.NothingInFilter -> EmptyState(
                icon = NexaIcons.Forum,
                title = stringResource(R.string.conversations_empty_filter_title),
                body = stringResource(emptyFilterBody(empty.filter)),
                action = {
                    NexaButton(
                        text = stringResource(R.string.conversations_empty_show_all),
                        onClick = onShowAll,
                        variant = NexaButtonVariant.Text,
                    )
                },
            )
            is ConversationsEmpty.NoSearchMatch -> EmptyState(
                icon = NexaIcons.Search,
                title = stringResource(R.string.conversations_empty_search_title),
                body = stringResource(R.string.conversations_empty_search_body, empty.query),
                action = {
                    NexaButton(
                        text = stringResource(R.string.conversations_search_clear),
                        onClick = onClearQuery,
                        variant = NexaButtonVariant.Text,
                    )
                },
            )
        }
    }
}

private fun emptyFilterBody(filter: ConversationFilter): Int = when (filter) {
    ConversationFilter.Connected -> R.string.conversations_empty_connected_body
    ConversationFilter.Trusted -> R.string.conversations_empty_trusted_body
    ConversationFilter.Blocked -> R.string.conversations_empty_blocked_body
    ConversationFilter.All -> R.string.conversations_empty_body
}
