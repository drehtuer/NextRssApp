package de.drehtuer.nextrss.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.ui.theme.Banner
import de.drehtuer.nextrss.ui.theme.BannerStyle
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SectionDivider
import de.drehtuer.nextrss.ui.theme.SectionLabel

/**
 * The choice of a widget's list (home-widget "Choosing the widget's list"): the state filter and the source, without
 * unread counts. Null [state] while the account is read; Done is disabled until then.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetConfigScreen(
    state: WidgetConfigScreenState?,
    onState: (StateFilter) -> Unit,
    onSource: (EntrySource) -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            NextRssTopBar(
                stringResource(R.string.widget_config_title),
                scroll,
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_cancel),
                        )
                    }
                },
            )
        },
        bottomBar = { Buttons(enabled = state != null, onDone, onCancel) },
    ) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets).padding(top = 8.dp).testTag(WidgetConfigTags.LIST)) {
            if (state != null) choices(state, onState, onSource)
        }
    }
}

private fun LazyListScope.choices(
    state: WidgetConfigScreenState,
    onState: (StateFilter) -> Unit,
    onSource: (EntrySource) -> Unit,
) {
    item { SectionLabel(stringResource(R.string.widget_config_state)) }
    items(state.choice.states, key = { "state-$it" }) { filter ->
        ChoiceRow(
            stringResource(filter.label),
            selected = state.selected.state == filter,
            level = 0,
            tag = WidgetConfigTags.state(filter),
        ) { onState(filter) }
    }
    item { SectionDivider() }
    item { SectionLabel(stringResource(R.string.widget_config_source)) }
    if (state.choice.loggedOut) {
        item {
            Banner(
                BannerStyle.INFO,
                stringResource(R.string.widget_config_logged_out),
                Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
            )
        }
    }
    items(state.choice.sources, key = { "source-${it.source}" }) { row ->
        val title = when (val title = row.title) {
            ListTitle.AllFeeds -> stringResource(R.string.widget_all_feeds)
            is ListTitle.Named -> title.name
        }
        ChoiceRow(
            title,
            selected = state.selected.source == row.source,
            level = row.level,
            tag = WidgetConfigTags.source(row.source),
        ) { onSource(row.source) }
    }
}

/** A radio button row; feeds in a folder are indented by their [level]. */
@Composable
private fun ChoiceRow(text: String, selected: Boolean, level: Int, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = ScreenPadding + (level * 24).dp, end = ScreenPadding).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Buttons(enabled: Boolean, onDone: () -> Unit, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = ScreenPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        Button(onClick = onDone, enabled = enabled) { Text(stringResource(R.string.widget_config_done)) }
    }
}

/** The name of a state filter, in the configuration and in the widget's header. */
internal val StateFilter.label: Int
    get() = when (this) {
        StateFilter.UNREAD -> R.string.widget_filter_unread
        StateFilter.READ -> R.string.widget_filter_read
        StateFilter.STARRED -> R.string.widget_filter_starred
    }
