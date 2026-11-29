package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceResult

/** A scripted [LoginFlowService] that records its calls. */
class FakeLoginFlowService(
    var initiateResult: InitiateResult = InitiateResult.Started(START),
    var pollResults: ArrayDeque<PollResult> = ArrayDeque(),
    var revokeResult: ServiceResult<Unit> = ServiceResult.Success(Unit),
) : LoginFlowService {
    val initiated = mutableListOf<String>()
    val polled = mutableListOf<LoginFlowStart>()
    val revoked = mutableListOf<Credentials>()

    override suspend fun initiate(serverUrl: String): InitiateResult {
        initiated += serverUrl
        return initiateResult
    }

    override suspend fun poll(start: LoginFlowStart): PollResult {
        polled += start
        return pollResults.removeFirstOrNull() ?: PollResult.NotYet
    }

    override suspend fun revokeAppPassword(credentials: Credentials): ServiceResult<Unit> {
        revoked += credentials
        return revokeResult
    }

    companion object {
        val START = LoginFlowStart(
            loginUrl = "https://cloud.example.org/login/v2/flow/token",
            pollEndpoint = "https://cloud.example.org/login/v2/poll",
            pollToken = "poll-token",
        )
    }
}
