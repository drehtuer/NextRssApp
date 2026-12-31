package de.drehtuer.nextrss.ui.entries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EmptyKind
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.SourceTree
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.ui.theme.Banner
import de.drehtuer.nextrss.ui.theme.BannerStyle
import de.drehtuer.nextrss.ui.theme.InsetDivider
import de.drehtuer.nextrss.ui.theme.LocalCompactRows
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SyncColors
import kotlinx.coroutines.launch

object EntryListTags {
    const val LIST = "entry-list"
    const val ROW = "entry-row"
    const val FILTER = "entry-filter"
    const val DRAWER = "source-drawer"
    const val SOURCE = "source-row"
}

/** What the entry list asks for; each callback only reports the user's input. */
interface EntryListActions {
    fun onRefresh() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    fun onOpen(itemId: Long) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    fun onSettings() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    fun onReconnect() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    fun onEntryMissingShown() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** A source was chosen in the drawer. */
    fun onSource(source: EntrySource) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** A state filter was chosen in the filter control. */
    fun onFilter(filter: StateFilter) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }
}

/**
 * The entries of the chosen list (entry-list spec): the drawer with the sources, the list title, the state filter
 * control and the rows. [state] is null until the stored entries are read, [sources] until the drawer's sources are;
 * [entryMissing] asks to tell the user once that an entry opened from the widget is gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryListScreen(
    state: EntryListState?,
    sources: SourceTree?,
    entryMissing: Boolean,
    actions: EntryListActions,
    drawerState: DrawerState = rememberDrawerState(DrawerValue.Closed),
) {
    val snackbar = remember { SnackbarHostState() }
    val missingMessage = stringResource(R.string.entry_missing)
    if (entryMissing) {
        LaunchedEffect(Unit) {
            snackbar.showSnackbar(missingMessage)
            actions.onEntryMissingShown()
        }
    }
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SourceDrawer(sources, state?.list?.source) { source ->
                scope.launch { drawerState.close() }
                actions.onSource(source)
            }
        },
    ) {
        val scroll = TopAppBarDefaults.pinnedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                NextRssTopBar(
                    title = state?.title?.text().orEmpty(),
                    scrollBehavior = scroll,
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                painterResource(R.drawable.ic_menu),
                                contentDescription = stringResource(R.string.entries_open_drawer),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = actions::onSettings) {
                            Icon(
                                painterResource(R.drawable.ic_settings),
                                contentDescription = stringResource(R.string.settings_title),
                            )
                        }
                    },
                )
            },
            snackbarHost = { MessageHost(snackbar) },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                state?.let { FilterControl(it.list.state, actions::onFilter) }
                state?.problem?.let { Problem(it, actions::onReconnect) }
                Entries(state, actions)
            }
        }
    }
}

@Composable
private fun MessageHost(snackbar: SnackbarHostState) {
    SnackbarHost(snackbar) {
        Snackbar(
            it,
            shape = MaterialTheme.shapes.small,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.padding(horizontal = ScreenPadding),
        )
    }
}

/** Unread, Read and Starred; the active one is marked by its checkmark as well as by colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterControl(active: StateFilter, onFilter: (StateFilter) -> Unit) {
    val filters = StateFilter.entries
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp).testTag(EntryListTags.FILTER),
    ) {
        filters.forEachIndexed { index, filter ->
            SegmentedButton(
                selected = filter == active,
                onClick = { onFilter(filter) },
                shape = SegmentedButtonDefaults.itemShape(index, filters.size),
                label = { Text(stringResource(filter.label), maxLines = 1) },
            )
        }
    }
}

private val StateFilter.label: Int
    get() = when (this) {
        StateFilter.UNREAD -> R.string.entries_filter_unread
        StateFilter.READ -> R.string.entries_filter_read
        StateFilter.STARRED -> R.string.entries_filter_starred
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Entries(state: EntryListState?, actions: EntryListActions) {
    val refreshing = state?.refreshing == true
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = actions::onRefresh,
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
            val empty = state?.emptyKind
            when {
                state == null -> Unit
                empty != null -> item { Empty(empty, Modifier.fillParentMaxSize()) }
                else -> items(state.entries, key = { it.itemId }) { entry ->
                    EntryRow(entry, actions::onOpen)
                    InsetDivider()
                }
            }
        }
    }
}

/**
 * A read row is dimmed: its title is lighter in weight as well as in colour. A starred row ends with a star icon
 * (entry-list "Read and starred rows"). With [LocalCompactRows] it has less space, but stays a 48 dp touch target.
 */
@Composable
private fun EntryRow(entry: EntrySummary, onOpen: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val compact = LocalCompactRows.current
    val readState = stringResource(R.string.entry_state_read)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else 72.dp)
            .testTag(EntryListTags.ROW)
            .clickable { onOpen(entry.itemId) }
            .semantics { if (!entry.unread) stateDescription = readState }
            .padding(horizontal = ScreenPadding, vertical = if (compact) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp, Alignment.CenterVertically),
        ) {
            Text(
                entry.title ?: stringResource(R.string.entry_untitled),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (entry.unread) FontWeight.Medium else FontWeight.Normal,
                color = if (entry.title == null || !entry.unread) colors.onSurfaceVariant else colors.onSurface,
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
        if (entry.starred) {
            Icon(
                painterResource(R.drawable.ic_star_filled),
                contentDescription = stringResource(R.string.entry_starred),
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Centred 120 dp above the true centre; names what the list is missing (entry-list "Empty state"). */
@Composable
private fun Empty(kind: EmptyKind, modifier: Modifier) {
    val (icon, text) = when (kind) {
        EmptyKind.NOTHING_UNREAD -> R.drawable.ic_rss_feed to R.string.entries_empty
        EmptyKind.NOTHING_READ -> R.drawable.ic_rss_feed to R.string.entries_empty_read
        EmptyKind.NOTHING_STARRED -> R.drawable.ic_star_outline to R.string.entries_empty_starred
    }
    Box(modifier.padding(horizontal = ScreenPadding), contentAlignment = Alignment.Center) {
        Column(Modifier.offset(y = (-120).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(
                stringResource(text),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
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
        SyncProblem.RECONNECT -> Banner(
            BannerStyle.ERROR,
            stringResource(R.string.entries_reconnect_message),
            modifier,
        ) {
            TextButton(
                onClick = onReconnect,
                colors = ButtonDefaults.textButtonColors(contentColor = SyncColors.current.onErrorContainer),
            ) { Text(stringResource(R.string.entries_reconnect)) }
        }
    }
}
