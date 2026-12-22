package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.FakeSettingsStore
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.sync.FakeStateChangeDelivery
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LogoutTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val store = FakeCredentialStore(credentials)
    private val service = FakeLoginFlowService()
    private val delivery = FakeStateChangeDelivery(pending = 3)
    private val events = mutableListOf<String>()
    private val localData = object : LocalData {
        override suspend fun clear() {
            events += "local data cleared"
        }
    }
    private val chosen = ReaderSettings(
        appList = EntryList(StateFilter.STARRED, EntrySource.Feed(3)),
        immersive = true,
        widgetLists = mapOf(7 to EntryList(StateFilter.STARRED, EntrySource.Folder(5))),
    )
    private val settings = FakeSettingsStore(chosen)
    private val logout = Logout(store, service, delivery, localData, settings) { events += "logged out" }

    private fun assertLoggedOutLocally() {
        assertNull(store.stored)
        assertEquals(listOf("local data cleared", "logged out"), events)
        assertEquals(chosen.loggedOut(), settings.settings.value)
    }

    private fun assertNothingDeleted() {
        assertNotNull(store.stored)
        assertTrue(events.isEmpty())
        assertEquals(chosen, settings.settings.value)
    }

    @Test
    fun `online, changes are delivered and the password revoked before deleting (User logs out while online)`() =
        runTest {
            assertEquals(LogoutResult.LoggedOut, logout())
            assertEquals(1, delivery.deliveries)
            assertEquals(listOf(credentials), service.revoked)
            assertLoggedOutLocally()
        }

    @Test
    fun `offline, nothing is deleted until the user confirms (User logs out while offline)`() = runTest {
        delivery.result = ServiceResult.Failure(ServiceError.Connectivity)
        assertEquals(LogoutResult.NeedsConfirmation(unsentChanges = 3, passwordStillValid = true), logout())
        assertTrue(service.revoked.isEmpty())
        assertNothingDeleted()
    }

    @Test
    fun `after the user confirms, the app logs out locally without contacting the server`() = runTest {
        delivery.result = ServiceResult.Failure(ServiceError.Connectivity)
        assertEquals(LogoutResult.LoggedOut, logout(confirmed = true))
        assertEquals(0, delivery.deliveries)
        assertTrue(service.revoked.isEmpty())
        assertLoggedOutLocally()
    }

    @Test
    fun `if the revocation fails, the password stays valid and the user has to confirm`() = runTest {
        service.revokeResult = ServiceResult.Failure(ServiceError.Server(500))
        assertEquals(LogoutResult.NeedsConfirmation(unsentChanges = 0, passwordStillValid = true), logout())
        assertNothingDeleted()
    }

    @Test
    fun `an app password the server already rejects counts as revoked`() = runTest {
        service.revokeResult = ServiceResult.Failure(ServiceError.Authentication)
        assertEquals(LogoutResult.LoggedOut, logout())
        assertLoggedOutLocally()
    }

    @Test
    fun `changes rejected for authentication are lost, but the password is no longer valid anyway`() = runTest {
        delivery.result = ServiceResult.Failure(ServiceError.Authentication)
        assertEquals(LogoutResult.NeedsConfirmation(unsentChanges = 3, passwordStillValid = false), logout())
        assertNothingDeleted()
    }

    @Test
    fun `without stored credentials, logout only clears local data`() = runTest {
        store.stored = null
        assertEquals(LogoutResult.LoggedOut, logout())
        assertEquals(0, delivery.deliveries)
        assertLoggedOutLocally()
    }
}

class LogoutSettingsTest {
    @Test
    fun `logout resets the lists before the app shows the login, so the next account starts with all feeds`() =
        runTest {
            val settings = FakeSettingsStore(ReaderSettings(appList = EntryList(StateFilter.READ, EntrySource.Feed(3))))
            var seenOnLoggedOut: ReaderSettings? = null
            val logout = Logout(
                FakeCredentialStore(),
                FakeLoginFlowService(),
                FakeStateChangeDelivery(),
                object : LocalData {
                    override suspend fun clear() = Unit
                },
                settings,
            ) { seenOnLoggedOut = settings.settings.value }

            logout()

            assertEquals(ReaderSettings(), seenOnLoggedOut)
        }
}
