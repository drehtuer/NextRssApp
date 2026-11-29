package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.FakeReadMarkDelivery
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class LogoutTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val store = FakeCredentialStore(credentials)
    private val service = FakeLoginFlowService()
    private val delivery = FakeReadMarkDelivery(pending = 3)
    private val events = mutableListOf<String>()
    private val localData = object : LocalData {
        override suspend fun clear() {
            events += "local data cleared"
        }
    }
    private val logout = Logout(store, service, delivery, localData) { events += "logged out" }

    private fun assertLoggedOutLocally() {
        assertNull(store.stored)
        assertEquals(listOf("local data cleared", "logged out"), events)
    }

    private fun assertNothingDeleted() {
        assertNotNull(store.stored)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `online, the read-marks are delivered and the app password revoked before deleting (User logs out while online)`() = runTest {
        assertEquals(LogoutResult.LoggedOut, logout())
        assertEquals(1, delivery.deliveries)
        assertEquals(listOf(credentials), service.revoked)
        assertLoggedOutLocally()
    }

    @Test
    fun `offline, nothing is deleted until the user confirms (User logs out while offline)`() = runTest {
        delivery.result = ServiceResult.Failure(ServiceError.Connectivity)
        assertEquals(LogoutResult.NeedsConfirmation(unsentReadMarks = 3, passwordStillValid = true), logout())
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
        assertEquals(LogoutResult.NeedsConfirmation(unsentReadMarks = 0, passwordStillValid = true), logout())
        assertNothingDeleted()
    }

    @Test
    fun `an app password the server already rejects counts as revoked`() = runTest {
        service.revokeResult = ServiceResult.Failure(ServiceError.Authentication)
        assertEquals(LogoutResult.LoggedOut, logout())
        assertLoggedOutLocally()
    }

    @Test
    fun `read-marks rejected for authentication are lost, but the password is no longer valid anyway`() = runTest {
        delivery.result = ServiceResult.Failure(ServiceError.Authentication)
        assertEquals(LogoutResult.NeedsConfirmation(unsentReadMarks = 3, passwordStillValid = false), logout())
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
