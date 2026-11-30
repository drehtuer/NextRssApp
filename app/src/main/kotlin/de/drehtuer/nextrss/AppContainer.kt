package de.drehtuer.nextrss

import android.content.Context
import androidx.work.WorkManager
import de.drehtuer.nextrss.data.DataStoreCredentialStore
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
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.MarkRead
import de.drehtuer.nextrss.domain.entry.OpenEntry
import de.drehtuer.nextrss.domain.entry.entryListState
import de.drehtuer.nextrss.domain.login.LoginFlowService
import de.drehtuer.nextrss.domain.login.LoginStateMachine
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.NewsService
import de.drehtuer.nextrss.domain.sync.ReadMarkDelivery
import de.drehtuer.nextrss.domain.sync.ReadMarkPusher
import de.drehtuer.nextrss.domain.sync.SyncEngine
import de.drehtuer.nextrss.domain.sync.SyncResult
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.domain.widget.widgetState
import de.drehtuer.nextrss.nextcloud.Nextcloud
import de.drehtuer.nextrss.nextcloud.NextcloudHttp
import de.drehtuer.nextrss.sync.SyncController
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient

/**
 * The app's object graph, wired by hand (design.md §1). It connects the use cases of :domain with the Nextcloud client
 * of :nextcloud, the stores of :data and WorkManager; it makes no decisions of its own.
 */
class AppContainer(
    /** Lives as long as the process; the credential store and the widget updates run in it. */
    val scope: CoroutineScope,
    database: NextRssDatabase,
    credentialStore: CredentialStore,
    val loginFlowService: LoginFlowService,
    newsService: (credentials: () -> Credentials?) -> NewsService,
    workManager: () -> WorkManager,
    /** The HTTP client for content images: HTTPS only and without cache, like the one for Nextcloud. */
    val imageHttpClient: () -> OkHttpClient,
    clock: () -> Instant = Instant::now,
) {
    val account = Account(credentialStore)
    val localStore = RoomLocalStore(database)
    val newsService: NewsService = newsService { account.state.value.credentials }
    val readMarks: ReadMarkDelivery = ReadMarkPusher(localStore, this.newsService)
    val syncEngine = SyncEngine(readMarks, this.newsService, localStore, localStore, account::authenticationFailed)

    // WorkManager is configured by the Application with a factory that reads this container, so it is created on use.
    val syncController: SyncController by lazy { SyncController(workManager()) }

    val markRead = MarkRead(localStore, clock) { syncController.requestReadMarkPush() }
    val openEntry = OpenEntry(localStore, EntryContent(HtmlContentParser()), markRead)
    val loginStateMachine = LoginStateMachine(clock)
    val logout = Logout(credentialStore, loginFlowService, readMarks, localStore) {
        account.loggedOut()
        syncController.clear()
    }

    /** What the entry list shows. */
    val entryListState: Flow<EntryListState> by lazy {
        combine(account.state, localStore.unreadEntries(), syncController.status, ::entryListState)
    }

    /** What the widget shows: the same entries and sync status as the entry list. */
    val widgetState: Flow<WidgetState> by lazy {
        combine(account.state, localStore.unreadEntries(), syncController.status) { a, e, s -> widgetState(a, e, s) }
    }

    /** Reads the stored account; called once when the process starts. */
    suspend fun loadAccount() = account.load()

    /** Login succeeded: store the credentials and run the first sync (feed-sync "Initial sync after login"). */
    suspend fun loggedIn(credentials: Credentials) {
        account.loggedIn(credentials)
        syncController.requestSync()
    }

    /** One sync, run by the sync worker; waits until the stored account is read, as the process may just have started. */
    suspend fun sync(): SyncResult {
        awaitAccount()
        return syncEngine.sync()
    }

    /** Delivers the queued read-marks, run by the push-reads worker. */
    suspend fun deliverReadMarks(): ServiceResult<Unit> {
        awaitAccount()
        return readMarks.deliver()
    }

    private suspend fun awaitAccount() {
        account.state.first { it != AccountState.Loading }
    }

    companion object {
        /** The container of the running app, with the real Keystore, database, network and WorkManager. */
        fun create(context: Context): AppContainer {
            val app = context.applicationContext
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val http by lazy { NextcloudHttp.client() }
            return AppContainer(
                scope = scope,
                database = NextRssDatabase.create(app),
                // In the no-backup directory: the encrypted app password is useless on another device anyway.
                credentialStore = DataStoreCredentialStore.create(File(app.noBackupFilesDir, "account.bin"), KeystoreSecretCipher(), scope),
                loginFlowService = Nextcloud.loginFlowService(http),
                newsService = { credentials -> Nextcloud.newsService(http, credentials) },
                workManager = { WorkManager.getInstance(app) },
                imageHttpClient = { http },
            )
        }
    }
}
