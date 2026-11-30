package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.Fixtures
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class AccountTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

    @Test
    fun `the state is unknown until the stored credentials are loaded`() {
        assertEquals(AccountState.Loading, Account(FakeCredentialStore(credentials)).state.value)
    }

    @Test
    fun `stored credentials mean logged in (Credentials survive restart)`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        account.load()
        assertEquals(AccountState.LoggedIn(credentials), account.state.value)
    }

    @Test
    fun `no stored credentials mean logged out`() = runTest {
        val account = Account(FakeCredentialStore())
        account.load()
        assertEquals(AccountState.LoggedOut, account.state.value)
    }

    @Test
    fun `logging in stores the credentials`() = runTest {
        val store = FakeCredentialStore()
        val account = Account(store)
        account.load()
        account.loggedIn(credentials)
        assertEquals(credentials, store.stored)
        assertEquals(AccountState.LoggedIn(credentials), account.state.value)
    }

    @Test
    fun `an authentication failure asks to reconnect (Rejected credentials)`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        account.load()
        account.authenticationFailed()
        assertEquals(AccountState.NeedsReconnect(credentials), account.state.value)
    }

    @Test
    fun `an authentication failure while not logged in changes nothing`() = runTest {
        val account = Account(FakeCredentialStore())
        account.authenticationFailed()
        assertEquals(AccountState.Loading, account.state.value)
        account.load()
        account.authenticationFailed()
        assertEquals(AccountState.LoggedOut, account.state.value)
    }

    @Test
    fun `logging in again after a rejection is logged in`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        account.load()
        account.authenticationFailed()
        val renewed = credentials.copy(appPassword = "new-app-password")
        account.loggedIn(renewed)
        assertEquals(AccountState.LoggedIn(renewed), account.state.value)
    }

    @Test
    fun `logging out is logged out`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        account.load()
        account.loggedOut()
        assertEquals(AccountState.LoggedOut, account.state.value)
    }

    @Test
    fun `the server URL to log in with again is the current account's`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        assertEquals(null, account.state.value.serverUrl)
        account.load()
        assertEquals(Fixtures.SERVER_URL, account.state.value.serverUrl)
        account.authenticationFailed()
        assertEquals(Fixtures.SERVER_URL, account.state.value.serverUrl)
        account.loggedOut()
        assertEquals(null, account.state.value.serverUrl)
    }

    @Test
    fun `requests use the credentials of the account, also while the server rejects them`() = runTest {
        val account = Account(FakeCredentialStore(credentials))
        assertEquals(null, account.state.value.credentials)
        account.load()
        assertEquals(credentials, account.state.value.credentials)
        account.authenticationFailed()
        assertEquals(credentials, account.state.value.credentials)
        account.loggedOut()
        assertEquals(null, account.state.value.credentials)
    }
}
