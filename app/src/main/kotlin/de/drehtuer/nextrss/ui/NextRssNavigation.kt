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
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil3.SingletonImageLoader
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.serverUrl
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.ui.entries.EntryListActions
import de.drehtuer.nextrss.ui.entries.EntryListScreen
import de.drehtuer.nextrss.ui.entries.EntryListViewModel
import de.drehtuer.nextrss.ui.entry.EntryScreen
import de.drehtuer.nextrss.ui.entry.EntryViewActions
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

/** The entry list; it shows the app's remembered list (`ReaderSettings.appList`). */
@Serializable
data object EntriesRoute

/** The entry [itemId], opened from [list]: the app's list, or a widget's (design.md §10). */
@Serializable
data class EntryRoute(val itemId: Long, val list: EntryList) {
    companion object {
        /** The navigation types of the arguments that are not basic types. */
        val typeMap = mapOf(kotlin.reflect.typeOf<EntryList>() to EntryListNavType)
    }
}

@Serializable
data object SettingsRoute

@Serializable
data object LicensesRoute

/** Set on the entry list's back stack entry when an entry to open was gone. */
private const val ENTRY_MISSING = "entryMissing"

/**
 * The screens (design.md §11). The start follows the account: the login without one, the entry list with one; a
 * logout returns to the login and a completed login leaves it. [deepLinks] carries what a widget asked to show: an
 * entry opens on top of the list, a list becomes the app's list.
 */
@Composable
fun NextRssNavigation(container: AppContainer, deepLinks: StateFlow<DeepLink?>, onDeepLinkHandled: () -> Unit) {
    val account by container.account.state.collectAsStateWithLifecycle()
    // Nothing is shown for the moment it takes to read the stored account.
    if (account == AccountState.Loading) return
    val nav = rememberNavController()
    val start = remember { if (account == AccountState.LoggedOut) LoginRoute() else EntriesRoute }

    NavHost(nav, startDestination = start) {
        loginScreen(container)
        entryListScreen(container, nav)
        entryScreen(container, nav)
        settingsScreens(container, nav)
    }

    LaunchedEffect(account) { followAccount(nav, account) }

    val link by deepLinks.collectAsStateWithLifecycle()
    LaunchedEffect(link, account) {
        val requested = link ?: return@LaunchedEffect
        // Without an account the login stays; the entry or the list cannot be shown anyway.
        if (account !is AccountState.LoggedOut) show(nav, container, requested)
        onDeepLinkHandled()
    }
}

private fun NavGraphBuilder.loginScreen(container: AppContainer) {
    composable<LoginRoute> { entry ->
        val route = entry.toRoute<LoginRoute>()
        val vm = viewModel { LoginViewModel(container, createSavedStateHandle(), route.serverUrl) }
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LaunchedEffect(vm) { vm.browserRequests.collect { openInBrowser(context, it) } }
        // The login result is fetched only when the app is in front again
        // (nextcloud-auth "Wait for return to the app").
        LifecycleResumeEffect(vm) {
            vm.dispatch(LoginEvent.Resumed)
            onPauseOrDispose {}
        }
        LoginScreen(state, vm::dispatch)
    }
}

private fun NavGraphBuilder.entryListScreen(container: AppContainer, nav: NavHostController) {
    composable<EntriesRoute> { entry ->
        val vm = viewModel { EntryListViewModel(container) }
        val state by vm.state.collectAsStateWithLifecycle()
        val sources by vm.sources.collectAsStateWithLifecycle()
        val missing by entry.savedStateHandle.getStateFlow(ENTRY_MISSING, false).collectAsStateWithLifecycle()
        EntryListScreen(
            state = state,
            sources = sources,
            entryMissing = missing,
            actions = object : EntryListActions {
                override fun onRefresh() = vm.refresh()

                override fun onOpen(itemId: Long) = nav.navigate(EntryRoute(itemId, state?.list ?: EntryList.DEFAULT))

                override fun onSettings() = nav.navigate(SettingsRoute)

                override fun onReconnect() = nav.navigate(LoginRoute(container.account.state.value.serverUrl))

                override fun onEntryMissingShown() {
                    entry.savedStateHandle[ENTRY_MISSING] = false
                }

                override fun onSource(source: EntrySource) = vm.chooseSource(source)

                override fun onFilter(filter: StateFilter) = vm.chooseFilter(filter)
            },
        )
    }
}

private fun NavGraphBuilder.entryScreen(container: AppContainer, nav: NavHostController) {
    composable<EntryRoute>(typeMap = EntryRoute.typeMap) { entry ->
        val route = entry.toRoute<EntryRoute>()
        val vm = viewModel { EntryViewModel(container, createSavedStateHandle(), route.itemId, route.list) }
        val pages by vm.pages.collectAsStateWithLifecycle()
        val immersive by vm.immersive.collectAsStateWithLifecycle()
        EntryScreen(
            pages = pages,
            pageState = { itemId -> vm.page(itemId).collectAsStateWithLifecycle().value },
            imageLoader = SingletonImageLoader.get(LocalContext.current),
            actions = object : EntryViewActions {
                override fun onBack() {
                    nav.popBackStack()
                }

                override fun onMissing() {
                    nav.previousBackStackEntry?.savedStateHandle?.set(ENTRY_MISSING, true)
                    nav.popBackStack()
                }

                override fun onSettled(page: Int) = vm.onSettled(page)

                override fun onStar(itemId: Long, starred: Boolean) = vm.setStarred(itemId, starred)

                override fun onMarkUnread(itemId: Long) = vm.markUnread(itemId)

                override fun onImmersive(event: ImmersiveEvent) = vm.onImmersive(event)
            },
            immersive = immersive,
        )
    }
}

private fun NavGraphBuilder.settingsScreens(container: AppContainer, nav: NavHostController) {
    composable<SettingsRoute> {
        val vm = viewModel { SettingsViewModel(container) }
        val state by vm.state.collectAsStateWithLifecycle()
        SettingsScreen(
            state = state,
            onAppTextSize = vm::changeAppTextSize,
            onWidgetTextSize = vm::changeWidgetTextSize,
            onCompactList = vm::setCompactList,
            onCompactWidget = vm::setCompactWidget,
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

/**
 * Shows what a widget asked for (design.md §10). An entry opens on top of the entry list, which shows the app's own
 * list, so Back leads there. A list becomes the app's list, and the entry list is shown.
 */
private suspend fun show(nav: NavHostController, container: AppContainer, link: DeepLink) {
    val route = when (link) {
        is DeepLink.Entry -> EntryRoute(link.itemId, link.list)
        is DeepLink.ShowList -> {
            container.showList(link.list)
            EntriesRoute
        }
    }
    nav.navigate(route) {
        popUpTo<EntriesRoute>()
        launchSingleTop = true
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
