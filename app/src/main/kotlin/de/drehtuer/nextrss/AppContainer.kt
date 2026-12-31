package de.drehtuer.nextrss

import android.content.Context
import androidx.work.WorkManager
import de.drehtuer.nextrss.data.DataStoreCredentialStore
import de.drehtuer.nextrss.data.DataStoreSettingsStore
import de.drehtuer.nextrss.data.KeystoreSecretCipher
import de.drehtuer.nextrss.data.NextRssDatabase
import de.drehtuer.nextrss.data.RoomLocalStore
import de.drehtuer.nextrss.domain.account.Account
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.CredentialStore
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.Logout
import de.drehtuer.nextrss.domain.account.credentials
import de.drehtuer.nextrss.domain.content.EntryContent
import de.drehtuer.nextrss.domain.content.HtmlContentParser
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.LoadEntry
import de.drehtuer.nextrss.domain.entry.MarkRead
import de.drehtuer.nextrss.domain.entry.MarkUnread
import de.drehtuer.nextrss.domain.entry.SetStarred
import de.drehtuer.nextrss.domain.entry.entryListState
import de.drehtuer.nextrss.domain.login.LoginFlowService
import de.drehtuer.nextrss.domain.login.LoginStateMachine
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.SettingsStore
import de.drehtuer.nextrss.domain.sync.NewsService
import de.drehtuer.nextrss.domain.sync.StateChangeDelivery
import de.drehtuer.nextrss.domain.sync.StateChangePusher
import de.drehtuer.nextrss.domain.sync.SyncEngine
import de.drehtuer.nextrss.domain.sync.SyncResult
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.widget.ConfigureWidget
import de.drehtuer.nextrss.domain.widget.WidgetConfigState
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.domain.widget.shownWidgetLists
import de.drehtuer.nextrss.domain.widget.widgetConfigState
import de.drehtuer.nextrss.domain.widget.widgetState
import de.drehtuer.nextrss.nextcloud.Nextcloud
import de.drehtuer.nextrss.nextcloud.NextcloudHttp
import de.drehtuer.nextrss.sync.SyncController
import de.drehtuer.nextrss.widget.WidgetLook
import de.drehtuer.nextrss.widget.widgetLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient

/**
 * The app's object graph, wired by hand (design.md §1). It connects the use cases of :domain with the Nextcloud client
 * of :nextcloud, the stores of :data and WorkManager; it makes no decisions of its own.
 */
class AppContainer(
    /** Lives as long as the process; the credential store and the widget updates run in it. */
    val scope: CoroutineScope,
    storage: Storage,
    network: Network,
    workManager: () -> WorkManager,
    clock: () -> java.time.Instant = java.time.Instant::now,
) {
    /** Where the app keeps its data: the database, the encrypted credentials and the reader's settings. */
    class Storage(val database: NextRssDatabase, val credentialStore: CredentialStore, val settings: SettingsStore)

    /** How the app reaches the network. */
    class Network(
        val loginFlowService: LoginFlowService,
        val newsService: (credentials: () -> Credentials?) -> NewsService,
        /** The HTTP client for content images: HTTPS only and without cache, like the one for Nextcloud. */
        val imageHttpClient: () -> OkHttpClient,
    )

    val account = Account(storage.credentialStore)
    val localStore = RoomLocalStore(storage.database)

    /** The reader's remembered lists, reading mode, text sizes and row spacing. */
    val settings: SettingsStore = storage.settings
    val loginFlowService = network.loginFlowService
    val imageHttpClient = network.imageHttpClient
    val newsService: NewsService = network.newsService { account.state.value.credentials }
    val syncEngine = SyncEngine(
        StateChangePusher(localStore, newsService),
        newsService,
        localStore,
        localStore,
        settings,
        account::authenticationFailed,
    )

    /** Delivers through the engine, so never while a sync runs. */
    val stateChanges: StateChangeDelivery = syncEngine

    // WorkManager is configured by the Application with a factory that reads this container, so it is created on use.
    val syncController: SyncController by lazy { SyncController(workManager()) }

    // A change on the device is delivered at once when there is a network (feed-sync "Prompt state change delivery").
    val markRead = MarkRead(localStore, clock) { syncController.requestPush() }
    val markUnread = MarkUnread(localStore, clock) { syncController.requestPush() }
    val setStarred = SetStarred(localStore, clock) { syncController.requestPush() }
    val loadEntry = LoadEntry(localStore, EntryContent(HtmlContentParser()))
    val loginStateMachine = LoginStateMachine(clock)

    // Logout resets the settings itself.
    val logout = Logout(storage.credentialStore, loginFlowService, stateChanges, localStore, settings) {
        account.loggedOut()
        syncController.clear()
    }

    /** What the entry list shows: the app's remembered list, `ReaderSettings.appList`. */
    val entryListState: Flow<EntryListState> by lazy {
        listState(settings.settings.map { it.appList }, ::entryListState)
    }

    /** Stores and forgets the lists of the widgets (home-widget "Choosing the widget's list"). */
    val configureWidget = ConfigureWidget(settings)

    /**
     * What the widget [appWidgetId] shows: its stored list (`ReaderSettings.widgetList`, all unread until one is
     * chosen) with the list's entries and title, and the same sync status as the entry list.
     */
    fun widgetState(appWidgetId: Int): Flow<WidgetState> =
        listState(settings.settings.map { it.widgetList(appWidgetId) }, ::widgetState)

    /**
     * What all widgets show together: the stored list of each widget, and the state of every list a widget shows
     * ([shownWidgetLists]), and their look. It changes whenever one widget's content or the look changes, so
     * the widgets are redrawn on it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val allWidgets: Flow<AllWidgets> by lazy {
        val shownSettings = settings.settings.map { it.widgetLists to it.widgetLook }.distinctUntilChanged()
        shownSettings.flatMapLatest { (lists, look) ->
            val shown = shownWidgetLists(ReaderSettings(widgetLists = lists))
            combine(shown.map { list -> listState(flowOf(list), ::widgetState).map { list to it } }) { states ->
                AllWidgets(lists, states.toMap(), look)
            }
        }
    }

    /** The text size and row spacing of all widgets (home-widget "Widget text size", "Compact widget rows"). */
    val widgetLook: Flow<WidgetLook> by lazy { settings.settings.map { it.widgetLook }.distinctUntilChanged() }

    /** What the configuration screen of the widget [appWidgetId] offers, from the account and the stored sources. */
    fun widgetConfigState(appWidgetId: Int): Flow<WidgetConfigState> =
        combine(account.state, settings.settings, localStore.folders(), localStore.feeds()) { a, s, folders, feeds ->
            widgetConfigState(a, s, appWidgetId, folders, feeds)
        }

    /**
     * Remembers [list] as the list the app shows (entry-list "Remembered list", home-widget "Open the list from the
     * header").
     */
    suspend fun showList(list: EntryList) = settings.update { it.copy(appList = list) }

    /** Reads the stored account; called once when the process starts. */
    suspend fun loadAccount() = account.load()

    /** Login succeeded: store the credentials and run the first sync (feed-sync "Initial sync after login"). */
    suspend fun loggedIn(credentials: Credentials) {
        account.loggedIn(credentials)
        syncController.requestSync()
    }

    /** One sync, run by the sync worker; waits for the stored account, as the process may just have started. */
    suspend fun sync(): SyncResult {
        awaitAccount()
        return syncEngine.sync()
    }

    /** Delivers the queued state changes, run by the push-changes worker. */
    suspend fun deliverChanges(): ServiceResult<Unit> {
        awaitAccount()
        return stateChanges.deliver()
    }

    private suspend fun awaitAccount() {
        account.state.first { it != AccountState.Loading }
    }

    /** The latest of [lists] with its title and entries, the account and the sync status, combined by [state]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> listState(
        lists: Flow<EntryList>,
        state: (AccountState, EntryList, ListTitle, List<EntrySummary>, SyncStatus) -> T,
    ): Flow<T> = lists.distinctUntilChanged().flatMapLatest { list ->
        val title = combine(localStore.folders(), localStore.feeds()) { folders, feeds -> list.title(folders, feeds) }
        combine(account.state, title, localStore.entries(list), syncController.status) { a, name, entries, status ->
            state(a, list, name, entries, status)
        }
    }

    /**
     * The stored [lists] of the widgets by `appWidgetId`, and the [states] of every list a widget shows; a widget
     * without a stored list shows `EntryList.DEFAULT`. All widgets have the same [look].
     */
    data class AllWidgets(
        val lists: Map<Int, EntryList>,
        val states: Map<EntryList, WidgetState>,
        val look: WidgetLook,
    )

    companion object {
        /** The container of the running app, with the real Keystore, database, network and WorkManager. */
        fun create(context: Context): AppContainer {
            val app = context.applicationContext
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val http by lazy { NextcloudHttp.client() }
            // In the no-backup directory: the encrypted app password is useless on another device anyway, and the
            // settings name folders and feeds of this account.
            val storage = Storage(
                database = NextRssDatabase.create(app),
                credentialStore = DataStoreCredentialStore.create(
                    java.io.File(app.noBackupFilesDir, "account.bin"),
                    KeystoreSecretCipher(),
                    scope,
                ),
                settings = DataStoreSettingsStore.create(
                    java.io.File(app.noBackupFilesDir, DataStoreSettingsStore.FILE_NAME),
                    scope,
                ),
            )
            val network = Network(
                loginFlowService = Nextcloud.loginFlowService(http),
                newsService = { credentials -> Nextcloud.newsService(http, credentials) },
                imageHttpClient = { http },
            )
            return AppContainer(scope, storage, network, workManager = { WorkManager.getInstance(app) })
        }
    }
}
