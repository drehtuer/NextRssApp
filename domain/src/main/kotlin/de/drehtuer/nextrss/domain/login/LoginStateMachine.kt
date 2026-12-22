package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.service.ServiceError
import java.time.Instant

/** Where the login is (nextcloud-auth "Browser-based login", "Wait for return to the app"). */
sealed interface LoginState {
    /** [input] is the text of the address field, which shows a fixed `https://` before it ([ServerUrl.fieldText]). */
    data class EnteringUrl(val input: String = "", val error: LoginError? = null) : LoginState {
        companion object {
            /** The URL step with [serverUrl], a URL the app already knows, in the address field. */
            fun forServer(serverUrl: String, error: LoginError? = null) =
                EnteringUrl(ServerUrl.fieldText(serverUrl), error)
        }
    }

    data class Initiating(val serverUrl: String) : LoginState

    /**
     * The login page is open in the browser; nothing is sent to the server until the app is in the foreground again.
     * [notFinished] is set once a check found that access was not granted yet; [error] if the check failed.
     */
    data class WaitingForBrowser(
        val serverUrl: String,
        val start: LoginFlowStart,
        val startedAt: Instant,
        val notFinished: Boolean = false,
        val error: ServiceError? = null,
    ) : LoginState

    data class Polling(val serverUrl: String, val start: LoginFlowStart, val startedAt: Instant) : LoginState

    data class LoggedIn(val credentials: Credentials) : LoginState

    data class Expired(val serverUrl: String) : LoginState
}

sealed interface LoginError {
    data class Url(val problem: ServerUrl.Problem) : LoginError

    data object NotNextcloud : LoginError

    data class Unreachable(val error: ServiceError) : LoginError
}

sealed interface LoginEvent {
    data class UrlChanged(val text: String) : LoginEvent

    data object Submit : LoginEvent

    data class InitiateSucceeded(val start: LoginFlowStart) : LoginEvent

    data class InitiateFailed(val failure: InitiateFailure) : LoginEvent

    /** The app came back to the foreground. */
    data object Resumed : LoginEvent

    /** The user asked to check again whether access was granted. */
    data object CheckAgain : LoginEvent

    data object ReopenBrowser : LoginEvent

    data class PollFinished(val result: PollResult) : LoginEvent

    data object StartOver : LoginEvent
}

/** What has to happen outside the state machine after a transition. */
sealed interface LoginEffect {
    data class Initiate(val serverUrl: String) : LoginEffect

    data class OpenBrowser(val url: String) : LoginEffect

    data class Poll(val start: LoginFlowStart) : LoginEffect

    data class StoreCredentials(val credentials: Credentials) : LoginEffect
}

data class LoginTransition(val state: LoginState, val effects: List<LoginEffect> = emptyList())

/** The login flow as a pure state machine; [now] is the clock used for the flow's expiry. */
class LoginStateMachine(private val now: () -> Instant) {
    fun transition(state: LoginState, event: LoginEvent): LoginTransition = when (state) {
        is LoginState.EnteringUrl -> enteringUrl(state, event)
        is LoginState.Initiating -> initiating(state, event)
        is LoginState.WaitingForBrowser -> waitingForBrowser(state, event)
        is LoginState.Polling -> polling(state, event)
        is LoginState.Expired -> expired(state, event)
        is LoginState.LoggedIn -> null
    } ?: LoginTransition(state)

    private fun enteringUrl(state: LoginState.EnteringUrl, event: LoginEvent) = when (event) {
        is LoginEvent.UrlChanged -> LoginTransition(LoginState.EnteringUrl(ServerUrl.fieldText(event.text)))
        LoginEvent.Submit -> when (val url = ServerUrl.parse(state.input)) {
            is ServerUrl.Valid -> LoginTransition(LoginState.Initiating(url.url), listOf(LoginEffect.Initiate(url.url)))
            is ServerUrl.Invalid -> LoginTransition(state.copy(error = LoginError.Url(url.problem)))
        }
        else -> null
    }

    private fun initiating(state: LoginState.Initiating, event: LoginEvent) = when (event) {
        is LoginEvent.InitiateSucceeded -> LoginTransition(
            LoginState.WaitingForBrowser(state.serverUrl, event.start, now()),
            listOf(LoginEffect.OpenBrowser(event.start.loginUrl)),
        )
        is LoginEvent.InitiateFailed -> {
            val error = when (val failure = event.failure) {
                InitiateFailure.NotNextcloud -> LoginError.NotNextcloud
                is InitiateFailure.Unreachable -> LoginError.Unreachable(failure.error)
            }
            LoginTransition(LoginState.EnteringUrl.forServer(state.serverUrl, error))
        }
        else -> null
    }

    private fun waitingForBrowser(state: LoginState.WaitingForBrowser, event: LoginEvent) = when (event) {
        LoginEvent.Resumed, LoginEvent.CheckAgain -> unlessExpired(state.serverUrl, state.startedAt) {
            LoginTransition(
                LoginState.Polling(state.serverUrl, state.start, state.startedAt),
                listOf(LoginEffect.Poll(state.start)),
            )
        }
        LoginEvent.ReopenBrowser -> unlessExpired(state.serverUrl, state.startedAt) {
            LoginTransition(state, listOf(LoginEffect.OpenBrowser(state.start.loginUrl)))
        }
        LoginEvent.StartOver -> LoginTransition(LoginState.EnteringUrl.forServer(state.serverUrl))
        else -> null
    }

    private fun polling(state: LoginState.Polling, event: LoginEvent) = if (event is LoginEvent.PollFinished) {
        when (val result = event.result) {
            is PollResult.Granted -> LoginTransition(
                LoginState.LoggedIn(result.credentials),
                listOf(LoginEffect.StoreCredentials(result.credentials)),
            )
            PollResult.NotYet -> unlessExpired(state.serverUrl, state.startedAt) {
                LoginTransition(
                    LoginState.WaitingForBrowser(state.serverUrl, state.start, state.startedAt, notFinished = true),
                )
            }
            is PollResult.Failed -> LoginTransition(
                LoginState.WaitingForBrowser(
                    state.serverUrl,
                    state.start,
                    state.startedAt,
                    notFinished = true,
                    error = result.error,
                ),
            )
        }
    } else {
        null
    }

    private fun expired(state: LoginState.Expired, event: LoginEvent) =
        if (event == LoginEvent.StartOver) LoginTransition(LoginState.EnteringUrl.forServer(state.serverUrl)) else null

    private inline fun unlessExpired(serverUrl: String, startedAt: Instant, transition: () -> LoginTransition) =
        if (now() >= startedAt.plus(FLOW_LIFETIME)) LoginTransition(LoginState.Expired(serverUrl)) else transition()

    companion object {
        /** How long Nextcloud keeps a Login Flow v2 token. */
        val FLOW_LIFETIME: java.time.Duration = java.time.Duration.ofMinutes(20)
    }
}

/**
 * The state to continue with after the process was restarted: a request that was in flight is lost, so the state
 * falls back to the step before it.
 */
fun LoginState.restored(): LoginState = when (this) {
    is LoginState.Initiating -> LoginState.EnteringUrl.forServer(serverUrl)
    is LoginState.Polling -> LoginState.WaitingForBrowser(serverUrl, start, startedAt)
    else -> this
}
