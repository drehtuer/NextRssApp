package de.drehtuer.nextrss.ui.login

import androidx.lifecycle.SavedStateHandle
import de.drehtuer.nextrss.domain.login.LoginFlowStart
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.login.restored
import java.time.Instant

/**
 * Keeps the login in the ViewModel's saved state, so a login whose browser page is open survives process death
 * (design.md §3). What is restored is :domain's [restored] state; errors are not kept.
 */
object LoginStateSaver {
    private const val KIND = "login.kind"
    private const val INPUT = "login.input"
    private const val SERVER = "login.server"
    private const val LOGIN_URL = "login.loginUrl"
    private const val POLL_ENDPOINT = "login.pollEndpoint"
    private const val POLL_TOKEN = "login.pollToken"
    private const val STARTED_AT = "login.startedAt"
    private const val NOT_FINISHED = "login.notFinished"

    private const val ENTERING = "entering"
    private const val WAITING = "waiting"
    private const val EXPIRED = "expired"

    fun save(handle: SavedStateHandle, state: LoginState) {
        handle.keys().filter { it.startsWith("login.") }.forEach { handle.remove<Any>(it) }
        when (val restorable = state.restored()) {
            is LoginState.EnteringUrl -> {
                handle[KIND] = ENTERING
                handle[INPUT] = restorable.input
            }
            is LoginState.WaitingForBrowser -> {
                handle[KIND] = WAITING
                handle[SERVER] = restorable.serverUrl
                handle[LOGIN_URL] = restorable.start.loginUrl
                handle[POLL_ENDPOINT] = restorable.start.pollEndpoint
                handle[POLL_TOKEN] = restorable.start.pollToken
                handle[STARTED_AT] = restorable.startedAt.toEpochMilli()
                handle[NOT_FINISHED] = restorable.notFinished
            }
            is LoginState.Expired -> {
                handle[KIND] = EXPIRED
                handle[SERVER] = restorable.serverUrl
            }
            // The account holds the credentials of a completed login; restored() never returns the others.
            else -> Unit
        }
    }

    /** The saved login, or null if there is none or it is incomplete. */
    fun restore(handle: SavedStateHandle): LoginState? = when (handle.get<String>(KIND)) {
        ENTERING -> handle.get<String>(INPUT)?.let { LoginState.EnteringUrl(it) }
        WAITING -> {
            val server = handle.get<String>(SERVER)
            val loginUrl = handle.get<String>(LOGIN_URL)
            val endpoint = handle.get<String>(POLL_ENDPOINT)
            val token = handle.get<String>(POLL_TOKEN)
            val startedAt = handle.get<Long>(STARTED_AT)
            if (server == null || loginUrl == null || endpoint == null || token == null || startedAt == null) {
                null
            } else {
                LoginState.WaitingForBrowser(
                    server,
                    LoginFlowStart(loginUrl, endpoint, token),
                    Instant.ofEpochMilli(startedAt),
                    notFinished = handle.get<Boolean>(NOT_FINISHED) ?: false,
                )
            }
        }
        EXPIRED -> handle.get<String>(SERVER)?.let { LoginState.Expired(it) }
        else -> null
    }
}
