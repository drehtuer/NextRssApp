package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.domain.sync.SyncStatus
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class EntryListStateTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)
    private val entries = listOf(EntrySummary(11, "B", "Feed", 20), EntrySummary(10, "A", "Feed", 10))

    @Test
    fun `the list shows the stored entries as they are`() {
        assertEquals(EntryListState(entries, refreshing = false, problem = null), entryListState(loggedIn, entries, SyncStatus.Idle))
    }

    @Test
    fun `a running sync shows the progress indicator (feed-sync Pull-to-refresh starts sync)`() {
        assertEquals(EntryListState(entries, refreshing = true, problem = null), entryListState(loggedIn, entries, SyncStatus.Running))
    }

    @Test
    fun `a failed sync keeps the entries and reports the problem (feed-sync No network)`() {
        assertEquals(
            EntryListState(entries, refreshing = false, problem = SyncProblem.UNREACHABLE),
            entryListState(loggedIn, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `a rejected account offers to reconnect (nextcloud-auth App password revoked)`() {
        assertEquals(
            EntryListState(entries, refreshing = false, problem = SyncProblem.RECONNECT),
            entryListState(AccountState.NeedsReconnect(credentials), entries, SyncStatus.Idle),
        )
    }

    @Test
    fun `no entries is the empty state, still with refresh and problem (entry-list Everything read)`() {
        val state = entryListState(loggedIn, emptyList(), SyncStatus.Failed(ServiceError.Server(503)))
        assertEquals(EntryListState(emptyList(), refreshing = false, problem = SyncProblem.SERVER_ERROR), state)
        assertEquals(true, state.isEmpty)
        assertEquals(false, entryListState(loggedIn, entries, SyncStatus.Idle).isEmpty)
    }
}
