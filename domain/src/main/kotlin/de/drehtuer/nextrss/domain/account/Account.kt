package de.drehtuer.nextrss.domain.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Whether the app has a Nextcloud account, and whether the server still accepts it. */
sealed interface AccountState {
    /** The stored credentials have not been read yet. */
    data object Loading : AccountState

    data object LoggedOut : AccountState

    data class LoggedIn(val credentials: Credentials) : AccountState

    /** The server rejected the credentials, e.g. because the app password was revoked (nextcloud-auth "Rejected credentials"). */
    data class NeedsReconnect(val credentials: Credentials) : AccountState
}

/** The server of the account, to start a new login with; null without an account. */
val AccountState.serverUrl: String?
    get() = credentials?.serverUrl

/** The credentials requests are sent with; null without an account. A rejected account keeps trying them. */
val AccountState.credentials: Credentials?
    get() = when (this) {
        is AccountState.LoggedIn -> credentials
        is AccountState.NeedsReconnect -> credentials
        AccountState.Loading, AccountState.LoggedOut -> null
    }

/** The account the app works with; the app's screens and the widget follow [state]. */
class Account(private val store: CredentialStore) {
    private val mutableState = MutableStateFlow<AccountState>(AccountState.Loading)
    val state: StateFlow<AccountState> = mutableState.asStateFlow()

    /** Reads the stored credentials (nextcloud-auth "Credentials survive restart"). */
    suspend fun load() {
        mutableState.value = store.load()?.let(AccountState::LoggedIn) ?: AccountState.LoggedOut
    }

    suspend fun loggedIn(credentials: Credentials) {
        store.save(credentials)
        mutableState.value = AccountState.LoggedIn(credentials)
    }

    /** The server answered a request with an authentication failure. */
    fun authenticationFailed() {
        mutableState.update { current ->
            if (current is AccountState.LoggedIn) AccountState.NeedsReconnect(current.credentials) else current
        }
    }

    fun loggedOut() {
        mutableState.value = AccountState.LoggedOut
    }
}
