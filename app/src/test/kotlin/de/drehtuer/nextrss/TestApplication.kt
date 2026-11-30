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
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.FakeCredentialStore
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.FakeNewsService
import de.drehtuer.nextrss.domain.sync.NewsService
import de.drehtuer.nextrss.nextcloud.NextcloudHttp
import de.drehtuer.nextrss.sync.NextRssWorkerFactory
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The application of every Robolectric test of :app (robolectric.properties): the real wiring, with an in-memory
 * database, the fakes of :domain instead of Keystore and network, and WorkManager's test setup.
 */
class TestApplication : NextRssApplication() {
    val server = FakeNewsService()
    val news = GatedNewsService(server)
    val loginService = FakeLoginFlowService()
    val credentialStore = FakeCredentialStore()

    /** The credentials the container gives the news service. */
    lateinit var newsCredentials: () -> Credentials?

    override fun createContainer(): AppContainer {
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(NextRssWorkerFactory { container })
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(this, config)
        return AppContainer(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            database = Room.inMemoryDatabaseBuilder(this, NextRssDatabase::class.java).build(),
            credentialStore = credentialStore,
            loginFlowService = loginService,
            newsService = { credentials ->
                newsCredentials = credentials
                news
            },
            workManager = { WorkManager.getInstance(this) },
            imageHttpClient = { NextcloudHttp.client() },
            clock = { NOW },
        )
    }

    companion object {
        val NOW: Instant = Instant.ofEpochSecond(1_764_100_000)
        val CREDENTIALS = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

        val current: TestApplication get() = ApplicationProvider.getApplicationContext<Context>() as TestApplication
    }
}

/** The fake server, whose requests can be held at [gate] to observe a sync while it runs. */
class GatedNewsService(private val server: FakeNewsService) : NewsService {
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun feeds(): ServiceResult<List<Feed>> {
        gate?.await()
        return server.feeds()
    }

    override suspend fun unreadItems(): ServiceResult<List<Item>> = server.unreadItems()

    override suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit> = server.markRead(itemIds)
}
