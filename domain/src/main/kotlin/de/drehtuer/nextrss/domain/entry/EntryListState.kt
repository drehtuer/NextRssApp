package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.sync.syncProblem

/** What an empty list says is missing (entry-list "Empty state", home-widget "Widget states"). */
enum class EmptyKind { NOTHING_UNREAD, NOTHING_READ, NOTHING_STARRED }

/** The empty state of a list with this filter. */
val StateFilter.emptyKind: EmptyKind
    get() = when (this) {
        StateFilter.UNREAD -> EmptyKind.NOTHING_UNREAD
        StateFilter.READ -> EmptyKind.NOTHING_READ
        StateFilter.STARRED -> EmptyKind.NOTHING_STARRED
    }

/**
 * What the entry list shows: the chosen [list] with its [title], the stored [entries] (so it works offline), the
 * pull-to-refresh progress while [refreshing], and the [problem] of the last sync, if any.
 */
data class EntryListState(
    val list: EntryList,
    val title: ListTitle,
    val entries: List<EntrySummary>,
    val refreshing: Boolean,
    val problem: SyncProblem?,
) {
    /** The empty state replaces the rows (entry-list "Empty state"). */
    val isEmpty: Boolean get() = entries.isEmpty()

    /** What the empty state names, or null while there are entries. */
    val emptyKind: EmptyKind? get() = if (isEmpty) list.state.emptyKind else null
}

/** The entry list's state; [title] is [EntryList.title] of [list]. */
fun entryListState(
    account: AccountState,
    list: EntryList,
    title: ListTitle,
    entries: List<EntrySummary>,
    status: SyncStatus,
): EntryListState = EntryListState(
    list,
    title,
    entries,
    refreshing = status == SyncStatus.Running,
    problem = syncProblem(account, status),
)
