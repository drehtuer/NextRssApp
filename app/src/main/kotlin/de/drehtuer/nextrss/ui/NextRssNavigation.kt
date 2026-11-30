package de.drehtuer.nextrss.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil3.SingletonImageLoader
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.serverUrl
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.ui.entries.EntryListScreen
import de.drehtuer.nextrss.ui.entries.EntryListViewModel
import de.drehtuer.nextrss.ui.entry.EntryScreen
import de.drehtuer.nextrss.ui.entry.EntryViewModel
import de.drehtuer.nextrss.ui.login.LoginScreen
import de.drehtuer.nextrss.ui.login.LoginViewModel
import de.drehtuer.nextrss.ui.settings.Licenses
import de.drehtuer.nextrss.ui.settings.LicensesScreen
import de.drehtuer.nextrss.ui.settings.SettingsScreen
import de.drehtuer.nextrss.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** [serverUrl] is set when reconnecting an account the server rejected. */
@Serializable
data class LoginRoute(val serverUrl: String? = null)

@Serializable
data object EntriesRoute

@Serializable
data class EntryRoute(val itemId: Long)

@Serializable
data object SettingsRoute

@Serializable
data object LicensesRoute

/** Set on the entry list's back stack entry when an entry to open was gone. */
private const val ENTRY_MISSING = "entryMissing"

/**
 * The screens (design.md §11). The start follows the account: the login without one, the entry list with one; a
 * logout returns to the login and a completed login leaves it. [requestedEntry] opens an entry on top of the list.
 */
@Composable
fun NextRssNavigation(container: AppContainer, requestedEntry: StateFlow<Long?>, onEntryRequestHandled: () -> Unit) {
    val account by container.account.state.collectAsStateWithLifecycle()
    // Nothing is shown for the moment it takes to read the stored account.
    if (account == AccountState.Loading) return
    val nav = rememberNavController()
    val start = remember { if (account == AccountState.LoggedOut) LoginRoute() else EntriesRoute }

    NavHost(nav, startDestination = start) {
        composable<LoginRoute> { entry ->
            val route = entry.toRoute<LoginRoute>()
            val vm = viewModel { LoginViewModel(container, createSavedStateHandle(), route.serverUrl) }
            val state by vm.state.collectAsStateWithLifecycle()
            val context = LocalContext.current
            LaunchedEffect(vm) { vm.browserRequests.collect { openInBrowser(context, it) } }
            // The login result is fetched only when the app is in front again (nextcloud-auth "Wait for return to the app").
            LifecycleResumeEffect(vm) {
                vm.dispatch(LoginEvent.Resumed)
                onPauseOrDispose {}
            }
            LoginScreen(state, vm::dispatch)
        }
        composable<EntriesRoute> { entry ->
            val vm = viewModel { EntryListViewModel(container) }
            val state by vm.state.collectAsStateWithLifecycle()
            val missing by entry.savedStateHandle.getStateFlow(ENTRY_MISSING, false).collectAsStateWithLifecycle()
            EntryListScreen(
                state = state,
                entryMissing = missing,
                onRefresh = vm::refresh,
                onOpen = { nav.navigate(EntryRoute(it)) },
                onSettings = { nav.navigate(SettingsRoute) },
                onReconnect = { nav.navigate(LoginRoute(container.account.state.value.serverUrl)) },
                onEntryMissingShown = { entry.savedStateHandle[ENTRY_MISSING] = false },
            )
        }
        composable<EntryRoute> { entry ->
            val route = entry.toRoute<EntryRoute>()
            val vm = viewModel { EntryViewModel(container, route.itemId) }
            val state by vm.state.collectAsStateWithLifecycle()
            EntryScreen(
                state = state,
                imageLoader = SingletonImageLoader.get(LocalContext.current),
                onBack = { nav.popBackStack() },
                onMissing = {
                    nav.previousBackStackEntry?.savedStateHandle?.set(ENTRY_MISSING, true)
                    nav.popBackStack()
                },
            )
        }
        composable<SettingsRoute> {
            val vm = viewModel { SettingsViewModel(container) }
            val state by vm.state.collectAsStateWithLifecycle()
            SettingsScreen(
                state = state,
                onLogout = vm::logoutRequested,
                onConfirmLogout = vm::logoutConfirmed,
                onConfirmOfflineLogout = vm::offlineLogoutConfirmed,
                onDismissDialog = vm::dialogDismissed,
                onLicenses = { nav.navigate(LicensesRoute) },
                onBack = { nav.popBackStack() },
            )
        }
        composable<LicensesRoute> {
            val context = LocalContext.current
            LicensesScreen(gplText = remember { Licenses.gplText(context) }, onBack = { nav.popBackStack() })
        }
    }

    LaunchedEffect(account) { followAccount(nav, account) }

    val requested by requestedEntry.collectAsStateWithLifecycle()
    LaunchedEffect(requested, account) {
        val itemId = requested ?: return@LaunchedEffect
        // Without an account the login stays; the entry cannot be shown anyway.
        if (account !is AccountState.LoggedOut) {
            nav.navigate(EntryRoute(itemId)) {
                popUpTo<EntriesRoute>()
                launchSingleTop = true
            }
        }
        onEntryRequestHandled()
    }
}

/** A logout leads to the login, a completed login to the entry list; each replaces the whole back stack. */
private fun followAccount(nav: NavHostController, account: AccountState) {
    val onLogin = nav.currentDestination?.hasRoute<LoginRoute>() == true
    val target = when {
        account == AccountState.LoggedOut && !onLogin -> LoginRoute()
        account is AccountState.LoggedIn && onLogin -> EntriesRoute
        else -> return
    }
    nav.navigate(target) { popUpTo(nav.graph.id) { inclusive = true } }
}

/** The login page opens in the phone's browser, with its existing Nextcloud session (design.md §3). */
private fun openInBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // No browser: the user can try again with "Open the browser again".
    }
}
