package de.drehtuer.nextrss.ui.entry

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.ui.theme.NextRssTopBar

/** Back, and the actions on [item] once it is shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopBar(item: Item?, scroll: TopAppBarScrollBehavior, actions: EntryViewActions) {
    NextRssTopBar(
        title = "",
        scrollBehavior = scroll,
        navigationIcon = {
            IconButton(onClick = actions::onBack) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = { item?.let { EntryActions(it, actions) } },
    )
}

/**
 * Star and open in browser in the bar; mark unread and share in the overflow menu. Open in browser and share are left
 * out when the entry has no link (entry-view "Open in browser", "Share").
 */
@Composable
private fun EntryActions(item: Item, actions: EntryViewActions) {
    val context = LocalContext.current
    IconToggleButton(checked = item.starred, onCheckedChange = { actions.onStar(item.id, it) }) {
        Icon(
            painterResource(if (item.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline),
            contentDescription = stringResource(R.string.entry_star),
        )
    }
    item.url?.let { url ->
        IconButton(onClick = { EntryLinks.start(context, EntryLinks.browser(url)) }) {
            Icon(
                painterResource(R.drawable.ic_open_in_browser),
                contentDescription = stringResource(R.string.entry_open_in_browser),
            )
        }
    }
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(
                painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.entry_more_actions),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuItem(R.string.entry_mark_unread, R.drawable.ic_mark_unread, enabled = !item.unread) {
                menu = false
                actions.onMarkUnread(item.id)
            }
            item.url?.let { url ->
                MenuItem(R.string.entry_share, R.drawable.ic_share) {
                    menu = false
                    EntryLinks.start(context, EntryLinks.share(item.title, url))
                }
            }
        }
    }
}

@Composable
private fun MenuItem(@StringRes text: Int, @DrawableRes icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(text)) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        enabled = enabled,
        onClick = onClick,
    )
}
