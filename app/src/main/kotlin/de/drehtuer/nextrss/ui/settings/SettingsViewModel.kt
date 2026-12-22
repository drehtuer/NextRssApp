package de.drehtuer.nextrss.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.domain.account.LogoutResult
import de.drehtuer.nextrss.domain.account.credentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The dialog shown while logging out. */
sealed interface LogoutDialog {
    data object Confirm : LogoutDialog

    data object Working : LogoutDialog

    /** The server could not be reached; logging out locally loses what :domain's Logout reported. */
    data class Offline(val unsentChanges: Int, val passwordStillValid: Boolean) : LogoutDialog
}

data class SettingsState(
    val serverUrl: String?,
    val loginName: String?,
    val versionName: String,
    val versionCode: Int,
    val dialog: LogoutDialog?,
)

/** Shows the account and runs :domain's Logout; the app returns to the login when the account is logged out. */
class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val dialog = MutableStateFlow<LogoutDialog?>(null)

    val state: StateFlow<SettingsState> = combine(container.account.state, dialog) { account, dialog ->
        val credentials = account.credentials
        SettingsState(
            credentials?.serverUrl,
            credentials?.loginName,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
            dialog,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SettingsState(null, null, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, null),
    )

    fun logoutRequested() {
        dialog.value = LogoutDialog.Confirm
    }

    fun logoutConfirmed() = logout(confirmed = false)

    fun offlineLogoutConfirmed() = logout(confirmed = true)

    fun dialogDismissed() {
        dialog.value = null
    }

    private fun logout(confirmed: Boolean) {
        dialog.value = LogoutDialog.Working
        viewModelScope.launch {
            dialog.value = when (val result = container.logout(confirmed)) {
                LogoutResult.LoggedOut -> null
                is LogoutResult.NeedsConfirmation -> result.run {
                    LogoutDialog.Offline(unsentChanges, passwordStillValid)
                }
            }
        }
    }
}
