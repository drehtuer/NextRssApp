package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EmptyKind
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.emptyKind
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.sync.syncProblem

/** How many entries a widget lists at most. */
const val WIDGET_ROW_LIMIT = 50

/** The state filters a widget can show (home-widget "Choosing the widget's list"); Unread is preselected. */
val WIDGET_STATE_FILTERS: List<StateFilter> = listOf(StateFilter.UNREAD, StateFilter.STARRED)

/** What one home-screen widget shows (home-widget spec). */
sealed interface WidgetState {
    /** The stored account has not been read yet. */
    data object Loading : WidgetState

    /** No account is connected; tapping the widget opens the login. */
    data object LoggedOut : WidgetState

    /**
     * The [entries] of the widget's [list], named [title] in the header; empty for the empty state. Starred entries
     * show their star marker ([EntrySummary.starred]). [failed] while the last refresh has failed.
     */
    data class Entries(
        val list: EntryList,
        val title: ListTitle,
        val entries: List<EntrySummary>,
        val refreshing: Boolean,
        val failed: Boolean,
    ) : WidgetState {
        /** What the empty state names, or null while there are entries. */
        val emptyKind: EmptyKind? get() = if (entries.isEmpty()) list.state.emptyKind else null
    }
}

/**
 * A widget's state from its [list], the list's [title] ([EntryList.title]), its [entries] as the app shows them and
 * the sync status; at most [WIDGET_ROW_LIMIT] entries.
 */
fun widgetState(
    account: AccountState,
    list: EntryList,
    title: ListTitle,
    entries: List<EntrySummary>,
    status: SyncStatus,
): WidgetState = when (account) {
    AccountState.Loading -> WidgetState.Loading
    AccountState.LoggedOut -> WidgetState.LoggedOut
    is AccountState.LoggedIn, is AccountState.NeedsReconnect -> WidgetState.Entries(
        list,
        title,
        entries.take(WIDGET_ROW_LIMIT),
        refreshing = status == SyncStatus.Running,
        failed = syncProblem(account, status) != null,
    )
}
