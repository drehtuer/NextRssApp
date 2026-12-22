package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.SourceRow
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.sourceTree
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.SettingsStore

/**
 * What the widget configuration screen offers (home-widget "Choosing the widget's list", "Changing the widget's
 * list").
 */
sealed interface WidgetConfigState {
    /** The stored account has not been read yet. */
    data object Loading : WidgetConfigState

    /**
     * The choice of a state filter among [states] and a source among [sources] (the drawer's rows; their counts are
     * not shown), starting with [preselected]. While [loggedOut] only all feeds can be chosen.
     */
    data class Choosing(
        val preselected: EntryList,
        val sources: List<SourceRow>,
        val loggedOut: Boolean,
        val states: List<StateFilter> = WIDGET_STATE_FILTERS,
    ) : WidgetConfigState
}

/**
 * The configuration screen of the widget [appWidgetId]. It preselects the widget's list in [settings]: all unread for a
 * widget being placed, which has none yet, and its current list for a widget being reconfigured. A state the widget
 * cannot show becomes Unread, a source that is not among the [folders] and [feeds] becomes all feeds. Without an
 * account no folders or feeds are known, so only all feeds is offered.
 */
fun widgetConfigState(
    account: AccountState,
    settings: ReaderSettings,
    appWidgetId: Int,
    folders: Collection<Folder>,
    feeds: Collection<Feed>,
): WidgetConfigState {
    val loggedOut = when (account) {
        AccountState.Loading -> return WidgetConfigState.Loading
        AccountState.LoggedOut -> true
        is AccountState.LoggedIn, is AccountState.NeedsReconnect -> false
    }
    val knownFolders = if (loggedOut) emptyList() else folders
    val knownFeeds = if (loggedOut) emptyList() else feeds
    val current = settings.widgetList(appWidgetId)
    val state = current.state.takeIf { it in WIDGET_STATE_FILTERS } ?: StateFilter.UNREAD
    return WidgetConfigState.Choosing(
        preselected = current.copy(state = state).resolve(knownFolders, knownFeeds),
        sources = sourceTree(knownFolders, knownFeeds, emptyMap()).rows,
        loggedOut = loggedOut,
    )
}

/** Every list a placed widget shows: each stored list, and all unread for the widgets without one. */
fun shownWidgetLists(settings: ReaderSettings): Set<EntryList> = settings.widgetLists.values.toSet() +
    EntryList.DEFAULT

/**
 * Stores and forgets the lists of the widgets in [settings]. Cancelling the configuration stores nothing: a widget
 * being placed then shows all unread, a widget being reconfigured keeps its list.
 */
class ConfigureWidget(private val settings: SettingsStore) {
    /** Stores [list] as the list of the widget [appWidgetId]; its state must be one of [WIDGET_STATE_FILTERS]. */
    suspend operator fun invoke(appWidgetId: Int, list: EntryList) {
        require(list.state in WIDGET_STATE_FILTERS) { "a widget cannot show ${list.state}" }
        settings.update { it.withWidgetList(appWidgetId, list) }
    }

    /** Forgets the lists of the widgets [appWidgetIds], which were removed from the home screen. */
    suspend fun removed(appWidgetIds: Collection<Int>) {
        settings.update { appWidgetIds.fold(it, ReaderSettings::withoutWidget) }
    }
}
