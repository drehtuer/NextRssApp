package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.domain.sync.SyncStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EntryListStateTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)
    private val entries = listOf(
        EntrySummary(11, "B", "Feed", 20, unread = true, starred = false),
        EntrySummary(10, "A", "Feed", 10, unread = true, starred = true),
    )
    private val list = EntryList()
    private val title = ListTitle.AllFeeds

    private fun state(
        entries: List<EntrySummary> = this.entries,
        refreshing: Boolean = false,
        problem: SyncProblem? = null,
    ) = EntryListState(list, title, entries, refreshing, problem)

    @Test
    fun `the list shows the stored entries as they are`() {
        assertEquals(state(), entryListState(loggedIn, list, title, entries, SyncStatus.Idle))
    }

    @Test
    fun `the state carries the list and its title for the top bar (entry-list List title)`() {
        val feedList = EntryList(StateFilter.STARRED, EntrySource.Feed(3))
        val named = ListTitle.Named("Example Comic")
        val shown = entryListState(loggedIn, feedList, named, entries, SyncStatus.Idle)
        assertEquals(feedList, shown.list)
        assertEquals(named, shown.title)
        assertEquals(entries, shown.entries)
        assertEquals(false, shown.refreshing)
        assertNull(shown.problem)
    }

    @Test
    fun `a running sync shows the progress indicator (feed-sync Pull-to-refresh starts sync)`() {
        assertEquals(state(refreshing = true), entryListState(loggedIn, list, title, entries, SyncStatus.Running))
    }

    @Test
    fun `a failed sync keeps the entries and reports the problem (feed-sync No network)`() {
        assertEquals(
            state(problem = SyncProblem.UNREACHABLE),
            entryListState(loggedIn, list, title, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `a rejected account offers to reconnect (nextcloud-auth App password revoked)`() {
        assertEquals(
            state(problem = SyncProblem.RECONNECT),
            entryListState(AccountState.NeedsReconnect(credentials), list, title, entries, SyncStatus.Idle),
        )
    }

    @Test
    fun `no entries is the empty state, still with refresh and problem (entry-list Everything read)`() {
        val shown = entryListState(loggedIn, list, title, emptyList(), SyncStatus.Failed(ServiceError.Server(503)))
        assertEquals(state(entries = emptyList(), problem = SyncProblem.SERVER_ERROR), shown)
        assertEquals(true, shown.isEmpty)
        assertEquals(EmptyKind.NOTHING_UNREAD, shown.emptyKind)
    }

    @Test
    fun `a list with entries has no empty state`() {
        val shown = entryListState(loggedIn, list, title, entries, SyncStatus.Idle)
        assertEquals(false, shown.isEmpty)
        assertNull(shown.emptyKind)
    }

    @Test
    fun `the empty state names what is missing (entry-list Everything read, Nothing starred)`() {
        val kinds = StateFilter.entries.associateWith { state ->
            entryListState(loggedIn, EntryList(state), title, emptyList(), SyncStatus.Idle).emptyKind
        }
        assertEquals(
            mapOf(
                StateFilter.UNREAD to EmptyKind.NOTHING_UNREAD,
                StateFilter.READ to EmptyKind.NOTHING_READ,
                StateFilter.STARRED to EmptyKind.NOTHING_STARRED,
            ),
            kinds,
        )
    }
}
