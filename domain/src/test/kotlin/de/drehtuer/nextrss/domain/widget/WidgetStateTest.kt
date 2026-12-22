package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.sync.SyncStatus
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class WidgetStateTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)
    private val entries = (10L downTo 1L).map {
        EntrySummary(it, "Item $it", "Feed", it, unread = true, starred = false)
    }

    @Test
    fun `before the account is read the widget waits`() {
        assertEquals(WidgetState.Loading, widgetState(AccountState.Loading, entries, SyncStatus.Idle))
    }

    @Test
    fun `without an account the widget shows the logged-out state (home-widget Not logged in)`() {
        assertEquals(
            WidgetState.LoggedOut,
            widgetState(AccountState.LoggedOut, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `the widget shows the same entries in the same order as the app (home-widget Widget matches the app)`() {
        assertEquals(
            WidgetState.Entries(entries, refreshing = false, failed = false),
            widgetState(loggedIn, entries, SyncStatus.Idle),
        )
    }

    @Test
    fun `the widget shows at most the row limit`() {
        val state = widgetState(loggedIn, entries, SyncStatus.Idle, rowLimit = 3) as WidgetState.Entries
        assertEquals(listOf(10L, 9L, 8L), state.entries.map { it.itemId })
    }

    @Test
    fun `the default row limit is 50`() {
        assertEquals(50, WIDGET_ROW_LIMIT)
    }

    @Test
    fun `a running sync shows progress (home-widget Refresh from widget)`() {
        assertEquals(
            WidgetState.Entries(entries, refreshing = true, failed = false),
            widgetState(loggedIn, entries, SyncStatus.Running),
        )
    }

    @Test
    fun `a failed sync keeps the entries and shows that the refresh failed (home-widget Refresh fails)`() {
        assertEquals(
            WidgetState.Entries(entries, refreshing = false, failed = true),
            widgetState(loggedIn, entries, SyncStatus.Failed(ServiceError.Connectivity)),
        )
    }

    @Test
    fun `a rejected account counts as failed`() {
        assertEquals(
            WidgetState.Entries(entries, refreshing = false, failed = true),
            widgetState(AccountState.NeedsReconnect(credentials), entries, SyncStatus.Idle),
        )
    }

    @Test
    fun `no entries is the empty state with the refresh button (home-widget Nothing unread)`() {
        assertEquals(
            WidgetState.Entries(emptyList(), refreshing = false, failed = false),
            widgetState(loggedIn, emptyList(), SyncStatus.Idle),
        )
    }
}
