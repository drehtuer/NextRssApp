package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.login.LoginState.EnteringUrl
import de.drehtuer.nextrss.domain.login.LoginState.LoggedIn
import de.drehtuer.nextrss.domain.login.LoginState.WaitingForBrowser
import de.drehtuer.nextrss.domain.service.ServiceError
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class LoginControllerTest {
    private val now = Instant.parse("2026-11-30T10:00:00Z")
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val service = FakeLoginFlowService()
    private val stored = mutableListOf<Credentials>()

    private fun TestScope.controller(initial: LoginState = EnteringUrl()) = LoginController(
        machine = LoginStateMachine { now },
        service = service,
        onCredentials = { stored += it },
        scope = backgroundScope,
        initial = initial,
    )

    @Test
    fun `submitting a URL starts the flow with the normalized URL and opens the browser`() = runTest {
        val controller = controller()
        controller.dispatch(LoginEvent.UrlChanged("cloud.example.org/"))
        controller.dispatch(LoginEvent.Submit)
        runCurrent()

        assertEquals(listOf("https://cloud.example.org"), service.initiated)
        assertEquals(FakeLoginFlowService.START.loginUrl, controller.browserRequests.first())
        assertEquals(WaitingForBrowser("https://cloud.example.org", FakeLoginFlowService.START, now), controller.state.value)
    }

    @Test
    fun `nothing is polled while the browser is in front`() = runTest {
        val controller = controller()
        controller.dispatch(LoginEvent.UrlChanged("cloud.example.org"))
        controller.dispatch(LoginEvent.Submit)
        runCurrent()

        assertTrue(service.polled.isEmpty())
    }

    @Test
    fun `a server that is not Nextcloud returns to the URL step with an error`() = runTest {
        service.initiateResult = InitiateResult.Failed(InitiateFailure.NotNextcloud)
        val controller = controller()
        controller.dispatch(LoginEvent.UrlChanged("cloud.example.org"))
        controller.dispatch(LoginEvent.Submit)
        runCurrent()

        assertEquals(EnteringUrl("https://cloud.example.org", LoginError.NotNextcloud), controller.state.value)
    }

    @Test
    fun `returning without having granted access polls once and reports not finished`() = runTest {
        val controller = controller(WaitingForBrowser(Fixtures.SERVER_URL, FakeLoginFlowService.START, now))
        controller.dispatch(LoginEvent.Resumed)
        runCurrent()

        assertEquals(1, service.polled.size)
        val state = assertIs<WaitingForBrowser>(controller.state.value)
        assertTrue(state.notFinished)
    }

    @Test
    fun `a failed poll keeps waiting and reports the error`() = runTest {
        service.pollResults.addLast(PollResult.Failed(ServiceError.Connectivity))
        val controller = controller(WaitingForBrowser(Fixtures.SERVER_URL, FakeLoginFlowService.START, now))
        controller.dispatch(LoginEvent.CheckAgain)
        runCurrent()

        assertEquals(ServiceError.Connectivity, assertIs<WaitingForBrowser>(controller.state.value).error)
    }

    @Test
    fun `granted access stores the credentials once and ends logged in`() = runTest {
        service.pollResults.addLast(PollResult.Granted(credentials))
        val controller = controller(WaitingForBrowser(Fixtures.SERVER_URL, FakeLoginFlowService.START, now))
        controller.dispatch(LoginEvent.Resumed)
        runCurrent()
        controller.dispatch(LoginEvent.Resumed)
        runCurrent()

        assertEquals(LoggedIn(credentials), controller.state.value)
        assertEquals(listOf(credentials), stored)
        assertEquals(1, service.polled.size)
    }

    @Test
    fun `reopening the browser asks for the login page again`() = runTest {
        val controller = controller(WaitingForBrowser(Fixtures.SERVER_URL, FakeLoginFlowService.START, now))
        controller.dispatch(LoginEvent.ReopenBrowser)

        assertEquals(FakeLoginFlowService.START.loginUrl, controller.browserRequests.first())
    }

    @Test
    fun `a new controller starts at the empty URL step`() = runTest {
        val controller = LoginController(LoginStateMachine { now }, service, { }, backgroundScope)
        assertEquals(EnteringUrl(), controller.state.value)
    }

    @Test
    fun `an ignored event has no effect`() = runTest {
        val controller = controller()
        controller.dispatch(LoginEvent.Resumed)
        runCurrent()

        assertEquals(EnteringUrl(), controller.state.value)
        assertTrue(service.initiated.isEmpty() && service.polled.isEmpty())
    }
}
