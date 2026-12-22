package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.EmptyKind
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.sync.SyncStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WidgetStateTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)
    private val entries = (10L downTo 1L).map {
        EntrySummary(
            it,
            "Item $it",
            "Feed",
            it,
            unread = true,
            starred =
            it == 5L,
        )
    }
    private val list = EntryList()
    private val title = ListTitle.AllFeeds

    private fun shown(
        entries: List<EntrySummary> = this.entries,
        refreshing: Boolean = false,
        failed: Boolean = false,
        list: EntryList = this.list,
        title: ListTitle = this.title,
    ) = WidgetState.Entries(list, title, entries, refreshing, failed)

    @Test
    fun `before the account is read the widget waits`() {
        assertEquals(WidgetState.Loading, widgetState(AccountState.Loading, list, title, entries, SyncStatus.Idle))
    }

    @Test
    fun `without an account the widget shows the logged-out state (home-widget Not logged in)`() {
        assertEquals(
            WidgetState.LoggedOut,
            widgetState(AccountState.LoggedOut, list, title, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `the widget shows the entries of its list in the app's order, with star markers (Widget matches the app)`() {
        val state = widgetState(loggedIn, list, title, entries, SyncStatus.Idle)
        assertEquals(shown(), state)
        assertEquals(listOf(5L), (state as WidgetState.Entries).entries.filter { it.starred }.map { it.itemId })
    }

    @Test
    fun `each widget carries its own list and its header names it (Two widgets, Header name)`() {
        val starredOfComic = EntryList(StateFilter.STARRED, EntrySource.Feed(3))
        val named = ListTitle.Named("Example Comic")
        val state = widgetState(loggedIn, starredOfComic, named, entries, SyncStatus.Idle) as WidgetState.Entries
        assertEquals(starredOfComic, state.list)
        assertEquals(StateFilter.STARRED, state.list.state)
        assertEquals(named, state.title)
    }

    @Test
    fun `the widget shows at most the row limit`() {
        val many = (60L downTo 1L).map { EntrySummary(it, "Item $it", "Feed", it, unread = true, starred = false) }
        val state = widgetState(loggedIn, list, title, many, SyncStatus.Idle) as WidgetState.Entries
        assertEquals((60L downTo 11L).toList(), state.entries.map { it.itemId })
    }

    @Test
    fun `the default row limit is 50`() {
        assertEquals(50, WIDGET_ROW_LIMIT)
    }

    @Test
    fun `a running sync shows progress (home-widget Refresh from widget)`() {
        assertEquals(shown(refreshing = true), widgetState(loggedIn, list, title, entries, SyncStatus.Running))
    }

    @Test
    fun `a failed sync keeps the entries and shows that the refresh failed (home-widget Refresh fails)`() {
        assertEquals(
            shown(failed = true),
            widgetState(loggedIn, list, title, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `a rejected account counts as failed`() {
        assertEquals(
            shown(failed = true),
            widgetState(AccountState.NeedsReconnect(credentials), list, title, entries, SyncStatus.Idle),
        )
    }

    @Test
    fun `an empty Unread widget says nothing unread, with the refresh button (home-widget Nothing unread)`() {
        val state = widgetState(loggedIn, list, title, emptyList(), SyncStatus.Idle) as WidgetState.Entries
        assertEquals(shown(entries = emptyList()), state)
        assertEquals(EmptyKind.NOTHING_UNREAD, state.emptyKind)
        assertEquals(false, state.refreshing)
    }

    @Test
    fun `an empty Starred widget says nothing starred (home-widget Nothing starred)`() {
        val starred = EntryList(StateFilter.STARRED)
        val state = widgetState(loggedIn, starred, title, emptyList(), SyncStatus.Idle) as WidgetState.Entries
        assertEquals(EmptyKind.NOTHING_STARRED, state.emptyKind)
    }

    @Test
    fun `a widget with entries has no empty state`() {
        assertNull((widgetState(loggedIn, list, title, entries, SyncStatus.Idle) as WidgetState.Entries).emptyKind)
    }

    @Test
    fun `a widget offers the Unread and Starred filters (home-widget Choosing the widget's list)`() {
        assertEquals(listOf(StateFilter.UNREAD, StateFilter.STARRED), WIDGET_STATE_FILTERS)
    }
}
