package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.sync.syncProblem

/**
 * What the entry list shows: the stored [entries] (so it works offline), the pull-to-refresh progress while
 * [refreshing], and the [problem] of the last sync, if any.
 */
data class EntryListState(val entries: List<EntrySummary>, val refreshing: Boolean, val problem: SyncProblem?) {
    /** The empty state replaces the rows (entry-list "Empty state"). */
    val isEmpty: Boolean get() = entries.isEmpty()
}

fun entryListState(account: AccountState, entries: List<EntrySummary>, status: SyncStatus): EntryListState =
    EntryListState(entries, refreshing = status == SyncStatus.Running, problem = syncProblem(account, status))
