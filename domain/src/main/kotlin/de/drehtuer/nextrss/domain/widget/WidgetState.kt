package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.sync.syncProblem

/** How many entries the widget lists at most (design.md §10). */
const val WIDGET_ROW_LIMIT = 50

/** What the home-screen widget shows (home-widget spec). */
sealed interface WidgetState {
    /** The stored account has not been read yet. */
    data object Loading : WidgetState

    /** No account is connected; tapping the widget opens the login. */
    data object LoggedOut : WidgetState

    /** The unread [entries], empty for the empty state; [failed] while the last refresh has failed. */
    data class Entries(val entries: List<EntrySummary>, val refreshing: Boolean, val failed: Boolean) : WidgetState
}

/** The widget's state from the same entries and sync status the app shows. */
fun widgetState(
    account: AccountState,
    entries: List<EntrySummary>,
    status: SyncStatus,
    rowLimit: Int = WIDGET_ROW_LIMIT,
): WidgetState = when (account) {
    AccountState.Loading -> WidgetState.Loading
    AccountState.LoggedOut -> WidgetState.LoggedOut
    is AccountState.LoggedIn, is AccountState.NeedsReconnect -> WidgetState.Entries(
        entries.take(rowLimit),
        refreshing = status == SyncStatus.Running,
        failed = syncProblem(account, status) != null,
    )
}
