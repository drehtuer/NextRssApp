package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceError
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

/** feed-sync "Sync failure feedback": what the entry list and the widget tell the user after a sync. */
class SyncProblemTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)

    @Test
    fun `no problem while idle or running`() {
        assertNull(syncProblem(loggedIn, SyncStatus.Idle))
        assertNull(syncProblem(loggedIn, SyncStatus.Running))
    }

    @Test
    fun `a connectivity failure means the server could not be reached (No network)`() {
        assertEquals(SyncProblem.UNREACHABLE, syncProblem(loggedIn, SyncStatus.Failed(ServiceError.Connectivity)))
    }

    @Test
    fun `an unexpected answer is a server error`() {
        assertEquals(SyncProblem.SERVER_ERROR, syncProblem(loggedIn, SyncStatus.Failed(ServiceError.Server(500))))
        assertEquals(SyncProblem.SERVER_ERROR, syncProblem(loggedIn, SyncStatus.Failed(ServiceError.Server(null))))
    }

    @Test
    fun `an authentication failure asks to reconnect (Authentication failure)`() {
        assertEquals(SyncProblem.RECONNECT, syncProblem(loggedIn, SyncStatus.Failed(ServiceError.Authentication)))
    }

    @Test
    fun `an account the server rejected asks to reconnect whatever the last sync did`() {
        val rejected = AccountState.NeedsReconnect(credentials)
        assertEquals(SyncProblem.RECONNECT, syncProblem(rejected, SyncStatus.Idle))
        assertEquals(SyncProblem.RECONNECT, syncProblem(rejected, SyncStatus.Running))
        assertEquals(SyncProblem.RECONNECT, syncProblem(rejected, SyncStatus.Failed(ServiceError.Connectivity)))
    }

    @Test
    fun `without an account there is nothing to report`() {
        assertNull(syncProblem(AccountState.LoggedOut, SyncStatus.Failed(ServiceError.Connectivity)))
        assertNull(syncProblem(AccountState.Loading, SyncStatus.Failed(ServiceError.Authentication)))
    }
}
