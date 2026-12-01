package de.drehtuer.nextrss.ui.entries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.ui.theme.Banner
import de.drehtuer.nextrss.ui.theme.BannerStyle
import de.drehtuer.nextrss.ui.theme.InsetDivider
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SyncColors

object EntryListTags {
    const val LIST = "entry-list"
    const val ROW = "entry-row"
}

/**
 * The unread entries of all feeds (entry-list spec). [state] is null until the stored entries are read;
 * [entryMissing] asks to tell the user once that an entry opened from the widget is gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryListScreen(
    state: EntryListState?,
    entryMissing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (Long) -> Unit,
    onSettings: () -> Unit,
    onReconnect: () -> Unit,
    onEntryMissingShown: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val missingMessage = stringResource(R.string.entry_missing)
    if (entryMissing) {
        LaunchedEffect(Unit) {
            snackbar.showSnackbar(missingMessage)
            onEntryMissingShown()
        }
    }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            NextRssTopBar(
                title = stringResource(R.string.app_name),
                scrollBehavior = scroll,
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = {
            SnackbarHost(snackbar) {
                Snackbar(
                    it,
                    shape = MaterialTheme.shapes.small,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = ScreenPadding),
                )
            }
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            state?.problem?.let { Problem(it, onReconnect) }
            val refreshing = state?.refreshing == true
            val pull = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = onRefresh,
                state = pull,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pull,
                        isRefreshing = refreshing,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                },
            ) {
                LazyColumn(Modifier.fillMaxSize().testTag(EntryListTags.LIST)) {
                    when {
                        state == null -> Unit
                        state.isEmpty -> item { Empty(Modifier.fillParentMaxSize()) }
                        else -> items(state.entries, key = { it.itemId }) { entry ->
                            Row(entry, onOpen)
                            InsetDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Row(entry: EntrySummary, onOpen: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .testTag(EntryListTags.ROW)
            .clickable { onOpen(entry.itemId) }
            .padding(horizontal = ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            entry.title ?: stringResource(R.string.entry_untitled),
            style = MaterialTheme.typography.bodyLarge,
            color = if (entry.title == null) colors.onSurfaceVariant else colors.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            entry.feedTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Centred 120 dp above the true centre. */
@Composable
private fun Empty(modifier: Modifier) {
    Box(modifier.padding(horizontal = ScreenPadding), contentAlignment = Alignment.Center) {
        Column(Modifier.offset(y = (-120).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painterResource(R.drawable.ic_rss_feed),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(stringResource(R.string.entries_empty), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(
                stringResource(R.string.entries_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** The server not reached in the offline style; a server error or rejected login in the error style. */
@Composable
private fun Problem(problem: SyncProblem, onReconnect: () -> Unit) {
    val modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)
    when (problem) {
        SyncProblem.UNREACHABLE -> Banner(BannerStyle.OFFLINE, stringResource(R.string.error_unreachable), modifier)
        SyncProblem.SERVER_ERROR -> Banner(BannerStyle.ERROR, stringResource(R.string.entries_sync_failed), modifier)
        SyncProblem.RECONNECT -> Banner(BannerStyle.ERROR, stringResource(R.string.entries_reconnect_message), modifier) {
            TextButton(
                onClick = onReconnect,
                colors = ButtonDefaults.textButtonColors(contentColor = SyncColors.current.onErrorContainer),
            ) { Text(stringResource(R.string.entries_reconnect)) }
        }
    }
}
