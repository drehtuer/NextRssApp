package de.drehtuer.nextrss.ui.entries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.ui.theme.ScreenPadding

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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            state?.problem?.let { Problem(it, onReconnect) }
            PullToRefreshBox(isRefreshing = state?.refreshing == true, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().testTag(EntryListTags.LIST)) {
                    when {
                        state == null -> Unit
                        state.isEmpty -> item { Empty(Modifier.fillParentMaxSize()) }
                        else -> items(state.entries, key = { it.itemId }) { entry ->
                            Row(entry, onOpen)
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Row(entry: EntrySummary, onOpen: (Long) -> Unit) {
    ListItem(
        headlineContent = {
            Text(entry.title ?: stringResource(R.string.entry_untitled), maxLines = 3, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = { Text(entry.feedTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag(EntryListTags.ROW).clickable { onOpen(entry.itemId) },
    )
}

@Composable
private fun Empty(modifier: Modifier) {
    Column(modifier.padding(ScreenPadding), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.entries_empty), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.entries_empty_hint), modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Problem(problem: SyncProblem, onReconnect: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp)) {
            val message = when (problem) {
                SyncProblem.UNREACHABLE -> R.string.error_unreachable
                SyncProblem.SERVER_ERROR -> R.string.entries_sync_failed
                SyncProblem.RECONNECT -> R.string.entries_reconnect_message
            }
            Text(stringResource(message), color = MaterialTheme.colorScheme.onErrorContainer)
            if (problem == SyncProblem.RECONNECT) {
                TextButton(onClick = onReconnect) { Text(stringResource(R.string.entries_reconnect)) }
            }
        }
    }
}
