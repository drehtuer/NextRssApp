package de.drehtuer.nextrss.ui.login

import androidx.lifecycle.SavedStateHandle
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.login.LoginError
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.service.ServiceError
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/** The login survives process death while the browser is in front (design.md §3). */
class LoginStateSaverTest {
    private val server = "https://cloud.example.org"
    private val start = FakeLoginFlowService.START
    private val startedAt = Instant.ofEpochSecond(1_764_000_000)

    private fun roundTrip(state: LoginState): LoginState? {
        val handle = SavedStateHandle()
        LoginStateSaver.save(handle, state)
        return LoginStateSaver.restore(handle)
    }

    @Test
    fun `nothing saved restores nothing`() {
        assertNull(LoginStateSaver.restore(SavedStateHandle()))
    }

    @Test
    fun `the entered URL is kept, its error is not`() {
        assertEquals(LoginState.EnteringUrl("cloud.example"), roundTrip(LoginState.EnteringUrl("cloud.example", LoginError.Url(ServerUrl.Problem.MALFORMED))))
    }

    @Test
    fun `a login being started is restored as the URL step, its request is lost`() {
        assertEquals(LoginState.EnteringUrl("cloud.example.org"), roundTrip(LoginState.Initiating(server)))
    }

    @Test
    fun `waiting for the browser is restored with the poll token, so the login can complete`() {
        val waiting = LoginState.WaitingForBrowser(server, start, startedAt, notFinished = true, error = ServiceError.Connectivity)
        assertEquals(waiting.copy(error = null), roundTrip(waiting))
    }

    @Test
    fun `a running check is restored as waiting for the browser`() {
        assertEquals(LoginState.WaitingForBrowser(server, start, startedAt), roundTrip(LoginState.Polling(server, start, startedAt)))
    }

    @Test
    fun `an expired login stays expired`() {
        assertEquals(LoginState.Expired(server), roundTrip(LoginState.Expired(server)))
    }

    @Test
    fun `a completed login is not saved, as the account holds the credentials`() {
        val handle = SavedStateHandle()
        LoginStateSaver.save(handle, LoginState.WaitingForBrowser(server, start, startedAt))
        LoginStateSaver.save(handle, LoginState.LoggedIn(Credentials(server, "reader", "secret")))
        assertNull(LoginStateSaver.restore(handle))
    }

    @Test
    fun `an incomplete saved state restores nothing`() {
        val handle = SavedStateHandle(mapOf("login.kind" to "waiting", "login.server" to server))
        assertNull(LoginStateSaver.restore(handle))
        assertNull(LoginStateSaver.restore(SavedStateHandle(mapOf("login.kind" to "unknown"))))
    }
}
