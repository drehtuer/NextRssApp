package de.drehtuer.nextrss

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.LogoutResult
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.SyncResult
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.sync.SyncController
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private val app = TestApplication.current
    private val container = app.container
    private val workManager = WorkManager.getInstance(app)

    private fun syncInfos() = workManager.getWorkInfosForUniqueWork(SyncController.SYNC).get()

    @Test
    fun `the real container builds all use cases`() {
        val real = AppContainer.create(ApplicationProvider.getApplicationContext<Context>())
        try {
            assertNotNull(real.account)
            assertNotNull(real.newsService)
            assertNotNull(real.loginFlowService)
            assertNotNull(real.readMarks)
            assertNotNull(real.syncEngine)
            assertNotNull(real.syncController)
            assertNotNull(real.markRead)
            assertNotNull(real.openEntry)
            assertNotNull(real.loginStateMachine)
            assertNotNull(real.logout)
            assertNotNull(real.entryListState)
            assertNotNull(real.widgetState)
            assertIs<OkHttpClient>(real.imageHttpClient())
        } finally {
            real.scope.cancel()
        }
    }

    @Test
    fun `the stored account is loaded when the app starts (Credentials survive restart)`() {
        awaitValue(container.account.state) { it == AccountState.LoggedOut }
        app.credentialStore.stored = TestApplication.CREDENTIALS
        runBlocking { container.loadAccount() }
        assertEquals(AccountState.LoggedIn(TestApplication.CREDENTIALS), container.account.state.value)
    }

    @Test
    fun `logging in stores the credentials and starts the first sync (feed-sync Initial sync after login)`() {
        app.server.feeds = listOf(feed(1))
        app.server.unread = listOf(item(10, 1))

        runBlocking { container.loggedIn(TestApplication.CREDENTIALS) }

        assertEquals(TestApplication.CREDENTIALS, app.credentialStore.stored)
        assertEquals(1, syncInfos().size)
        awaitTrue { syncInfos().single().state == WorkInfo.State.SUCCEEDED }
        assertEquals(listOf("feeds", "items"), app.server.requests)
    }

    @Test
    fun `requests are sent with the credentials of the current account`() = runBlocking {
        container.loadAccount()
        assertEquals(null, app.newsCredentials())
        container.account.loggedIn(TestApplication.CREDENTIALS)
        assertEquals(TestApplication.CREDENTIALS, app.newsCredentials())
    }

    @Test
    fun `a sync waits for the stored account and runs the sync engine`() = runBlocking {
        app.server.feeds = listOf(feed(1))
        app.server.unread = listOf(item(10, 1))
        container.account.loggedIn(TestApplication.CREDENTIALS)

        assertEquals(SyncResult.Success, container.sync())
        assertEquals(listOf(10L), awaitValue(container.entryListState) { it.entries.isNotEmpty() }.entries.map { it.itemId })
    }

    @Test
    fun `marking an entry read queues its delivery`() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1))))

        assertTrue(container.markRead(10))

        val push = workManager.getWorkInfosForUniqueWork(SyncController.PUSH_READS).get().single()
        assertEquals(WorkInfo.State.ENQUEUED, push.state)
        assertEquals(ServiceResult.Success(Unit), container.deliverReadMarks())
        assertEquals(listOf(listOf(10L)), app.server.markedRead)
    }

    @Test
    fun `logout clears the account, the local data and the work, and the widget shows the logged-out state`() = runBlocking {
        container.loggedIn(TestApplication.CREDENTIALS)
        awaitTrue { syncInfos().single().state == WorkInfo.State.SUCCEEDED }

        assertEquals(LogoutResult.LoggedOut, container.logout())

        assertEquals(AccountState.LoggedOut, container.account.state.value)
        assertEquals(null, app.credentialStore.stored)
        assertEquals(listOf(TestApplication.CREDENTIALS), app.loginService.revoked)
        assertEquals(WidgetState.LoggedOut, awaitValue(container.widgetState) { it == WidgetState.LoggedOut })
        assertEquals(SyncStatus.Idle, awaitValue(container.syncController.status) { it == SyncStatus.Idle })
    }
}
