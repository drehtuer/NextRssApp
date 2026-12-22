package de.drehtuer.nextrss.ui.entries

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.SourceRow
import de.drehtuer.nextrss.domain.entry.SourceTree
import de.drehtuer.nextrss.ui.theme.ScreenPadding

/** A list title as the user reads it: the app's name for all feeds, else the folder name or feed title. */
@Composable
fun ListTitle.text(): String = when (this) {
    ListTitle.AllFeeds -> stringResource(R.string.entries_all_feeds)
    is ListTitle.Named -> name
}

/**
 * The drawer of the entry list (entry-list "Choosing the source"): the rows of [sources] in their order, each with its
 * unread count, feeds of a folder indented below it. The row of [selected] is marked by a checkmark as well as by
 * colour. Nothing but the sheet is shown while [sources] is null.
 */
@Composable
fun SourceDrawer(sources: SourceTree?, selected: EntrySource?, onChoose: (EntrySource) -> Unit) {
    ModalDrawerSheet(Modifier.testTag(EntryListTags.DRAWER)) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = ScreenPadding + 12.dp, vertical = 16.dp),
        )
        LazyColumn {
            items(sources?.rows.orEmpty(), key = { it.source.toString() }) { row ->
                SourceItem(row, row.source == selected) { onChoose(row.source) }
            }
        }
    }
}

@Composable
private fun SourceItem(row: SourceRow, selected: Boolean, onClick: () -> Unit) {
    val icon = when {
        selected -> R.drawable.ic_check
        row.source is EntrySource.All -> R.drawable.ic_all_inbox
        row.source is EntrySource.Folder -> R.drawable.ic_folder
        else -> R.drawable.ic_rss_feed
    }
    NavigationDrawerItem(
        label = {
            Text(
                row.title.text(),
                fontWeight = if (selected) FontWeight.Bold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        selected = selected,
        onClick = onClick,
        icon = { Icon(painterResource(icon), contentDescription = null) },
        badge = { Text(row.unreadCount.toString()) },
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .padding(start = FEED_INDENT * row.level)
            .testTag(EntryListTags.SOURCE),
    )
}

private val FEED_INDENT = 24.dp
