package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.login.LoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.SettingsStore
import de.drehtuer.nextrss.domain.sync.StateChangeDelivery

/** Everything the app keeps about the account's folders, feeds, entries and queued changes, which logout deletes. */
interface LocalData {
    suspend fun clear()
}

sealed interface LogoutResult {
    data object LoggedOut : LogoutResult

    /**
     * The server could not be reached. Logging out now loses [unsentChanges] queued state changes (read, unread, star,
     * unstar) and, if [passwordStillValid], leaves the app password valid on the server; the user has to confirm.
     */
    data class NeedsConfirmation(val unsentChanges: Int, val passwordStillValid: Boolean) : LogoutResult
}

/**
 * Logs out (nextcloud-auth "Logout"): delivers the queued state changes, revokes the app password on the server, then
 * deletes the credentials and all local data, resets the remembered lists ([ReaderSettings.loggedOut]) and runs
 * [onLoggedOut]. If the server cannot be reached, nothing is deleted until the call is repeated with
 * `confirmed = true`.
 */
class Logout(
    private val credentialStore: CredentialStore,
    private val service: LoginFlowService,
    private val delivery: StateChangeDelivery,
    private val localData: LocalData,
    private val settings: SettingsStore,
    private val onLoggedOut: suspend () -> Unit,
) {
    suspend operator fun invoke(confirmed: Boolean = false): LogoutResult {
        val credentials = credentialStore.load()
        if (credentials != null && !confirmed) {
            val delivered = delivery.deliver()
            if (delivered is ServiceResult.Failure) {
                return LogoutResult.NeedsConfirmation(
                    unsentChanges = delivery.pendingCount(),
                    passwordStillValid = delivered.error != ServiceError.Authentication,
                )
            }
            val revoked = service.revokeAppPassword(credentials)
            // A password the server rejects is no longer valid, which is what revoking it was for.
            if (revoked is ServiceResult.Failure && revoked.error != ServiceError.Authentication) {
                return LogoutResult.NeedsConfirmation(unsentChanges = 0, passwordStillValid = true)
            }
        }
        localData.clear()
        credentialStore.clear()
        settings.update(ReaderSettings::loggedOut)
        onLoggedOut()
        return LogoutResult.LoggedOut
    }
}
