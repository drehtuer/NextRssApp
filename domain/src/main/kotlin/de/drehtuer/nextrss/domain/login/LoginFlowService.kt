package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult

/** A started Nextcloud Login Flow v2: the page to open in the browser, and where to poll for the result. */
data class LoginFlowStart(val loginUrl: String, val pollEndpoint: String, val pollToken: String) {
    override fun toString(): String = "LoginFlowStart(loginUrl=$loginUrl, pollEndpoint=$pollEndpoint, pollToken=***)"
}

/** The answer to one poll of the login flow. */
sealed interface PollResult {
    /** The user granted access; the server returned an app password. */
    data class Granted(val credentials: Credentials) : PollResult

    /** Not granted (yet). Nextcloud answers the same for a flow that has expired. */
    data object NotYet : PollResult

    data class Failed(val error: ServiceError) : PollResult
}

/** Why the login flow could not be started. */
sealed interface InitiateFailure {
    /** The server answered, but not the way a Nextcloud instance does (nextcloud-auth "Server is not a Nextcloud instance"). */
    data object NotNextcloud : InitiateFailure

    data class Unreachable(val error: ServiceError) : InitiateFailure
}

/** Nextcloud Login Flow v2 and app password revocation. */
interface LoginFlowService {
    /** Starts the flow on [serverUrl]: the result carries the login page for the browser. */
    suspend fun initiate(serverUrl: String): InitiateResult

    suspend fun poll(start: LoginFlowStart): PollResult

    /** Deletes the app password of [credentials] on the server, so it cannot be used anymore. */
    suspend fun revokeAppPassword(credentials: Credentials): ServiceResult<Unit>
}

sealed interface InitiateResult {
    data class Started(val start: LoginFlowStart) : InitiateResult

    data class Failed(val failure: InitiateFailure) : InitiateResult
}
