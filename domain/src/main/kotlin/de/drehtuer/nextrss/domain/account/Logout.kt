package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.login.LoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.ReadMarkDelivery

/** Everything the app keeps about the account's feeds and entries, which logout deletes. */
interface LocalData {
    suspend fun clear()
}

sealed interface LogoutResult {
    data object LoggedOut : LogoutResult

    /**
     * The server could not be reached. Logging out now loses [unsentReadMarks] read-marks and, if
     * [passwordStillValid], leaves the app password valid on the server; the user has to confirm.
     */
    data class NeedsConfirmation(val unsentReadMarks: Int, val passwordStillValid: Boolean) : LogoutResult
}

/**
 * Logs out (nextcloud-auth "Logout"): delivers the queued read-marks, revokes the app password on the server, then
 * deletes the credentials and all local data and runs [onLoggedOut]. If the server cannot be reached, nothing is
 * deleted until the call is repeated with `confirmed = true`.
 */
class Logout(
    private val credentialStore: CredentialStore,
    private val service: LoginFlowService,
    private val delivery: ReadMarkDelivery,
    private val localData: LocalData,
    private val onLoggedOut: suspend () -> Unit,
) {
    suspend operator fun invoke(confirmed: Boolean = false): LogoutResult {
        val credentials = credentialStore.load()
        if (credentials != null && !confirmed) {
            val delivered = delivery.deliver()
            if (delivered is ServiceResult.Failure) {
                return LogoutResult.NeedsConfirmation(
                    unsentReadMarks = delivery.pendingCount(),
                    passwordStillValid = delivered.error != ServiceError.Authentication,
                )
            }
            val revoked = service.revokeAppPassword(credentials)
            // A password the server rejects is no longer valid, which is what revoking it was for.
            if (revoked is ServiceResult.Failure && revoked.error != ServiceError.Authentication) {
                return LogoutResult.NeedsConfirmation(unsentReadMarks = 0, passwordStillValid = true)
            }
        }
        localData.clear()
        credentialStore.clear()
        onLoggedOut()
        return LogoutResult.LoggedOut
    }
}
