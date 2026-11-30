package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.service.ServiceError

/** Whether a sync is running and how the last one ended; the entry list and the widget follow the same status. */
sealed interface SyncStatus {
    /** No sync is running, and the last one succeeded or there was none. */
    data object Idle : SyncStatus

    /** A sync is requested or running. */
    data object Running : SyncStatus

    data class Failed(val error: ServiceError) : SyncStatus
}

/** What the user is told after a sync (feed-sync "Sync failure feedback"). */
enum class SyncProblem {
    /** The server could not be reached. */
    UNREACHABLE,

    /** The server answered, but not as expected. */
    SERVER_ERROR,

    /** The server rejected the credentials; the user is offered to log in again (nextcloud-auth "Rejected credentials"). */
    RECONNECT,
}

/** The problem to show for [status]; an account the server rejected needs reconnecting whatever the last sync did. */
fun syncProblem(account: AccountState, status: SyncStatus): SyncProblem? = when {
    account is AccountState.NeedsReconnect -> SyncProblem.RECONNECT
    account !is AccountState.LoggedIn || status !is SyncStatus.Failed -> null
    else -> when (status.error) {
        ServiceError.Connectivity -> SyncProblem.UNREACHABLE
        ServiceError.Authentication -> SyncProblem.RECONNECT
        is ServiceError.Server -> SyncProblem.SERVER_ERROR
    }
}
