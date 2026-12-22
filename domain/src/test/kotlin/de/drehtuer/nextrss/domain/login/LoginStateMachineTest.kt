package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.login.LoginEffect.Initiate
import de.drehtuer.nextrss.domain.login.LoginEffect.OpenBrowser
import de.drehtuer.nextrss.domain.login.LoginEffect.Poll
import de.drehtuer.nextrss.domain.login.LoginEffect.StoreCredentials
import de.drehtuer.nextrss.domain.login.LoginState.EnteringUrl
import de.drehtuer.nextrss.domain.login.LoginState.Expired
import de.drehtuer.nextrss.domain.login.LoginState.Initiating
import de.drehtuer.nextrss.domain.login.LoginState.LoggedIn
import de.drehtuer.nextrss.domain.login.LoginState.Polling
import de.drehtuer.nextrss.domain.login.LoginState.WaitingForBrowser
import de.drehtuer.nextrss.domain.service.ServiceError
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/**
 * Every (state, event) pair of the login state machine (design.md §14: state machines are tested exhaustively).
 * [handled] lists the pairs that change something; every other pair must leave the state as it is, without effects.
 */
class LoginStateMachineTest {
    private val now = Instant.parse("2026-11-30T10:00:00Z")
    private val machine = LoginStateMachine { now }

    private val server = Fixtures.SERVER_URL

    /** [server] as the address field holds it: the field shows a fixed `https://` before it. */
    private val field = "cloud.example.org"
    private val start = FakeLoginFlowService.START
    private val credentials = Credentials(server, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val fresh = now.minus(Duration.ofMinutes(1))

    /** Started exactly as long ago as the flow lives: the boundary counts as expired. */
    private val expired = now.minus(LoginStateMachine.FLOW_LIFETIME)

    private val states: Map<String, LoginState> = linkedMapOf(
        "EnteringUrl(valid)" to EnteringUrl("cloud.example.org"),
        "EnteringUrl(http)" to EnteringUrl("http://cloud.example.org", LoginError.NotNextcloud),
        "Initiating" to Initiating(server),
        "WaitingForBrowser" to WaitingForBrowser(server, start, fresh),
        "WaitingForBrowser(expired)" to WaitingForBrowser(server, start, expired, notFinished = true),
        "Polling" to Polling(server, start, fresh),
        "Polling(expired)" to Polling(server, start, expired),
        "LoggedIn" to LoggedIn(credentials),
        "Expired" to Expired(server),
    )

    private val events: Map<String, LoginEvent> = linkedMapOf(
        "UrlChanged" to LoginEvent.UrlChanged("new.example.org"),
        "UrlChanged(https)" to LoginEvent.UrlChanged("https://new.example.org"),
        "UrlChanged(http)" to LoginEvent.UrlChanged("http://new.example.org"),
        "Submit" to LoginEvent.Submit,
        "InitiateSucceeded" to LoginEvent.InitiateSucceeded(start),
        "InitiateFailed(NotNextcloud)" to LoginEvent.InitiateFailed(InitiateFailure.NotNextcloud),
        "InitiateFailed(Unreachable)" to
            LoginEvent.InitiateFailed(InitiateFailure.Unreachable(ServiceError.Connectivity)),
        "Resumed" to LoginEvent.Resumed,
        "CheckAgain" to LoginEvent.CheckAgain,
        "ReopenBrowser" to LoginEvent.ReopenBrowser,
        "PollFinished(Granted)" to LoginEvent.PollFinished(PollResult.Granted(credentials)),
        "PollFinished(NotYet)" to LoginEvent.PollFinished(PollResult.NotYet),
        "PollFinished(Failed)" to LoginEvent.PollFinished(PollResult.Failed(ServiceError.Connectivity)),
        "StartOver" to LoginEvent.StartOver,
    )

    private val handled: Map<Pair<String, String>, LoginTransition> = mapOf(
        // Entering the URL: typing clears an earlier error; submitting validates (nextcloud-auth "Server URL entry").
        ("EnteringUrl(valid)" to "UrlChanged") to LoginTransition(EnteringUrl("new.example.org")),
        ("EnteringUrl(http)" to "UrlChanged") to LoginTransition(EnteringUrl("new.example.org")),
        // The field shows https:// before the address, so a pasted one is dropped ("Pasted HTTPS URL"); http:// is
        // kept, so that submitting rejects it.
        ("EnteringUrl(valid)" to "UrlChanged(https)") to LoginTransition(EnteringUrl("new.example.org")),
        ("EnteringUrl(http)" to "UrlChanged(https)") to LoginTransition(EnteringUrl("new.example.org")),
        ("EnteringUrl(valid)" to "UrlChanged(http)") to LoginTransition(EnteringUrl("http://new.example.org")),
        ("EnteringUrl(http)" to "UrlChanged(http)") to LoginTransition(EnteringUrl("http://new.example.org")),
        ("EnteringUrl(valid)" to "Submit") to LoginTransition(Initiating(server), listOf(Initiate(server))),
        ("EnteringUrl(http)" to "Submit") to LoginTransition(
            EnteringUrl("http://cloud.example.org", LoginError.Url(ServerUrl.Problem.NOT_HTTPS)),
        ),

        // Starting the flow opens the browser, and nothing is polled yet ("Login page opens in browser").
        ("Initiating" to "InitiateSucceeded") to
            LoginTransition(WaitingForBrowser(server, start, now), listOf(OpenBrowser(start.loginUrl))),
        ("Initiating" to "InitiateFailed(NotNextcloud)") to LoginTransition(
            EnteringUrl(field, LoginError.NotNextcloud),
        ),
        ("Initiating" to "InitiateFailed(Unreachable)") to LoginTransition(
            EnteringUrl(field, LoginError.Unreachable(ServiceError.Connectivity)),
        ),

        // Back in the app: poll once, unless the flow has expired ("Wait for return to the app").
        ("WaitingForBrowser" to "Resumed") to LoginTransition(Polling(server, start, fresh), listOf(Poll(start))),
        ("WaitingForBrowser" to "CheckAgain") to LoginTransition(Polling(server, start, fresh), listOf(Poll(start))),
        ("WaitingForBrowser" to "ReopenBrowser") to
            LoginTransition(WaitingForBrowser(server, start, fresh), listOf(OpenBrowser(start.loginUrl))),
        ("WaitingForBrowser" to "StartOver") to LoginTransition(EnteringUrl(field)),
        ("WaitingForBrowser(expired)" to "Resumed") to LoginTransition(Expired(server)),
        ("WaitingForBrowser(expired)" to "CheckAgain") to LoginTransition(Expired(server)),
        ("WaitingForBrowser(expired)" to "ReopenBrowser") to LoginTransition(Expired(server)),
        ("WaitingForBrowser(expired)" to "StartOver") to LoginTransition(EnteringUrl(field)),

        // The poll's answer ("Login completed in browser", "Returned without completing login", "Login token expired").
        ("Polling" to "PollFinished(Granted)") to
            LoginTransition(LoggedIn(credentials), listOf(StoreCredentials(credentials))),
        ("Polling" to "PollFinished(NotYet)") to
            LoginTransition(WaitingForBrowser(server, start, fresh, notFinished = true)),
        ("Polling" to "PollFinished(Failed)") to LoginTransition(
            WaitingForBrowser(server, start, fresh, notFinished = true, error = ServiceError.Connectivity),
        ),
        ("Polling(expired)" to "PollFinished(Granted)") to
            LoginTransition(LoggedIn(credentials), listOf(StoreCredentials(credentials))),
        ("Polling(expired)" to "PollFinished(NotYet)") to LoginTransition(Expired(server)),
        ("Polling(expired)" to "PollFinished(Failed)") to LoginTransition(
            WaitingForBrowser(server, start, expired, notFinished = true, error = ServiceError.Connectivity),
        ),

        ("Expired" to "StartOver") to LoginTransition(EnteringUrl(field)),
    )

    @TestFactory
    fun `every state and event pair`(): List<DynamicTest> = states.flatMap { (stateName, state) ->
        events.map { (eventName, event) ->
            val expected = handled[stateName to eventName] ?: LoginTransition(state)
            val label = if (stateName to eventName in handled) "" else " (ignored)"
            DynamicTest.dynamicTest("$stateName + $eventName$label") {
                assertEquals(expected, machine.transition(state, event))
            }
        }
    }

    @Test
    fun `the table only names states and events that exist`() {
        assertTrue(handled.keys.all { (state, event) -> state in states && event in events })
    }

    @Test
    fun `starting the flow never polls before the app is resumed`() {
        val waiting = machine.transition(Initiating(server), LoginEvent.InitiateSucceeded(start))
        assertTrue(waiting.effects.none { it is Poll })
    }

    @Test
    fun `the URL step for a known server shows it without the https the field shows before it`() {
        assertEquals(EnteringUrl(field), EnteringUrl.forServer(server))
        val error = LoginError.NotNextcloud
        assertEquals(EnteringUrl(field, error), EnteringUrl.forServer(server, error))
        assertEquals(EnteringUrl(""), EnteringUrl.forServer(""))
    }

    @Nested
    inner class Restoring {
        @Test
        fun `an interrupted initiation goes back to the URL step`() {
            assertEquals(EnteringUrl(field), Initiating(server).restored())
        }

        @Test
        fun `an interrupted poll goes back to waiting for the browser`() {
            assertEquals(WaitingForBrowser(server, start, fresh), Polling(server, start, fresh).restored())
        }

        @Test
        fun `other states are kept`() {
            listOf(
                EnteringUrl("x"),
                WaitingForBrowser(server, start, fresh),
                LoggedIn(credentials),
                Expired(server),
            ).forEach {
                assertEquals(it, it.restored())
            }
        }
    }
}
