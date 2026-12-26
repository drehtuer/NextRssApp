package de.drehtuer.nextrss

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import de.drehtuer.nextrss.data.NextRssDatabase
import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.CredentialStore
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.FakeCredentialStore
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.FakeSettingsStore
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.SettingsStore
import de.drehtuer.nextrss.domain.sync.FakeNewsService
import de.drehtuer.nextrss.domain.sync.NewsService
import de.drehtuer.nextrss.nextcloud.NextcloudHttp
import de.drehtuer.nextrss.sync.NextRssWorkerFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * The application of every Robolectric test of :app (robolectric.properties): the real wiring, with an in-memory
 * database, the fakes of :domain instead of Keystore and network, and WorkManager's test setup.
 */
open class TestApplication : NextRssApplication() {
    val server = FakeNewsService()
    val news = GatedNewsService(server)
    val loginService = FakeLoginFlowService()
    val credentialStore = FakeCredentialStore()
    val settings = FakeSettingsStore()
    val gatedSettings = GatedSettingsStore(settings)

    /** The credentials the container gives the news service. */
    lateinit var newsCredentials: () -> Credentials?

    /** The store the container reads the account from; [LoadingAccountApplication] holds it. */
    protected open fun containerCredentialStore(): CredentialStore = credentialStore

    override fun createContainer(): AppContainer {
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(NextRssWorkerFactory { container })
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(this, config)
        return AppContainer(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            storage = AppContainer.Storage(
                database = Room.inMemoryDatabaseBuilder(this, NextRssDatabase::class.java).build(),
                credentialStore = containerCredentialStore(),
                settings = gatedSettings,
            ),
            network = AppContainer.Network(
                loginFlowService = loginService,
                newsService = { credentials ->
                    newsCredentials = credentials
                    news
                },
                imageHttpClient = { NextcloudHttp.client() },
            ),
            workManager = { WorkManager.getInstance(this) },
            clock = { NOW },
        )
    }

    companion object {
        val NOW: java.time.Instant = java.time.Instant.ofEpochSecond(1_764_100_000)
        val CREDENTIALS = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

        /** The requests of one sync that had nothing to deliver, in their order (feed-sync). */
        val SYNC_REQUESTS = listOf("folders", "feeds", "items/unread", "items/recent", "items/starred")

        val current: TestApplication get() = ApplicationProvider.getApplicationContext<Context>() as TestApplication
    }
}

/** The app right after its process started: the stored account is not read before [accountGate] is completed. */
class LoadingAccountApplication : TestApplication() {
    val accountGate = CompletableDeferred<Unit>()

    override fun containerCredentialStore(): CredentialStore = object : CredentialStore by credentialStore {
        override suspend fun load(): Credentials? {
            accountGate.await()
            return credentialStore.load()
        }
    }
}

/** The fake server, whose sync can be held at [gate], before its first download, to observe it while it runs. */
class GatedNewsService(private val server: FakeNewsService) : NewsService by server {
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun folders(): ServiceResult<List<Folder>> {
        gate?.await()
        return server.folders()
    }
}

/** The fake settings, whose reading can be held at [gate], to observe what is shown before stored data is read. */
class GatedSettingsStore(private val store: FakeSettingsStore) : SettingsStore by store {
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    override val settings: Flow<ReaderSettings> = flow {
        gate?.await()
        emitAll(store.settings)
    }
}
