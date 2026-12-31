package de.drehtuer.nextrss.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.domain.account.LogoutResult
import de.drehtuer.nextrss.domain.account.credentials
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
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
    val appTextSize: UiTextSize = UiTextSize.P100,
    val widgetTextSize: UiTextSize = UiTextSize.P100,
    val compactList: Boolean = false,
    val compactWidget: Boolean = false,
)

/**
 * Shows the account and runs :domain's Logout; the app returns to the login when the account is logged out. Shows and
 * stores the text sizes and the row spacing of the app and the widget (app-settings "Text size section", "Row spacing
 * section").
 */
class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val dialog = MutableStateFlow<LogoutDialog?>(null)

    val state: StateFlow<SettingsState> = combine(
        container.account.state,
        dialog,
        container.settings.settings,
    ) { account, dialog, settings ->
        val credentials = account.credentials
        SettingsState(
            credentials?.serverUrl,
            credentials?.loginName,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
            dialog,
            settings.appTextSize,
            settings.widgetTextSize,
            settings.compactList,
            settings.compactWidget,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SettingsState(null, null, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, null),
    )

    /** Stores the app's text size after one [step], `UiTextSize::larger` or `smaller`; at a limit it stays. */
    fun changeAppTextSize(step: (UiTextSize) -> UiTextSize?) =
        update { it.copy(appTextSize = step(it.appTextSize) ?: it.appTextSize) }

    /** Stores the text size of all widgets after one [step], like [changeAppTextSize]. */
    fun changeWidgetTextSize(step: (UiTextSize) -> UiTextSize?) =
        update { it.copy(widgetTextSize = step(it.widgetTextSize) ?: it.widgetTextSize) }

    /** Stores whether the entry list has compact rows. */
    fun setCompactList(compact: Boolean) = update { it.copy(compactList = compact) }

    /** Stores whether all widgets have compact rows. */
    fun setCompactWidget(compact: Boolean) = update { it.copy(compactWidget = compact) }

    private fun update(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }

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
