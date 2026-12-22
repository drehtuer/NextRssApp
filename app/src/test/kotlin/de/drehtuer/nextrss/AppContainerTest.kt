package de.drehtuer.nextrss

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.LogoutResult
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.sync.StateChange
import de.drehtuer.nextrss.domain.sync.StateRequest
import de.drehtuer.nextrss.domain.sync.SyncResult
import de.drehtuer.nextrss.domain.sync.SyncStatus
import de.drehtuer.nextrss.domain.widget.WidgetConfigState
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.sync.SyncController
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private val app = TestApplication.current
    private val container = app.container
    private val workManager = WorkManager.getInstance(app)

    private fun syncInfos() = workManager.getWorkInfosForUniqueWork(SyncController.SYNC).get()

    private fun pushInfos() = workManager.getWorkInfosForUniqueWork(SyncController.PUSH_CHANGES).get()

    /** Feed 1 "Example Comic" in folder 5 "Comics" with unread 10, read 11 and starred 12; feed 2 with unread 20. */
    private fun stored() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic", folderId = 5), feed(2)),
                itemsToUpsert = listOf(
                    item(10, 1),
                    item(11, 1, unread = false),
                    item(12, 1, unread = false, starred = true),
                    item(20, 2),
                ),
                foldersToUpsert = listOf(folder(5, "Comics")),
            ),
        )
    }

    @Test
    fun `the real container builds all use cases`() {
        val real = AppContainer.create(ApplicationProvider.getApplicationContext<Context>())
        try {
            listOf(
                real.account, real.localStore, real.settings, real.newsService, real.loginFlowService,
                real.stateChanges, real.syncEngine, real.syncController, real.markRead, real.markUnread,
                real.setStarred, real.loadEntry, real.loginStateMachine, real.logout, real.entryListState,
                real.configureWidget, real.allWidgets,
            ).forEach(::assertNotNull)
            assertTrue(real.imageHttpClient() is OkHttpClient)
            // The settings file does not exist yet: the defaults.
            assertEquals(ReaderSettings(), runBlocking { real.settings.settings.first() })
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
        app.server.items = listOf(item(10, 1))

        runBlocking { container.loggedIn(TestApplication.CREDENTIALS) }

        assertEquals(TestApplication.CREDENTIALS, app.credentialStore.stored)
        assertEquals(1, syncInfos().size)
        awaitTrue { syncInfos().single().state == WorkInfo.State.SUCCEEDED }
        assertEquals(TestApplication.SYNC_REQUESTS, app.server.requests)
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
        app.server.items = listOf(item(10, 1))
        container.account.loggedIn(TestApplication.CREDENTIALS)

        assertEquals(SyncResult.Success, container.sync())
        val state = awaitValue(container.entryListState) { it.entries.isNotEmpty() }
        assertEquals(listOf(10L), state.entries.map { it.itemId })
    }

    @Test
    fun `a sync resolves the remembered lists against the new feeds (Source that disappeared)`() = runBlocking {
        app.server.feeds = listOf(feed(1))
        container.account.loggedIn(TestApplication.CREDENTIALS)
        app.settings.settings.value = ReaderSettings(appList = EntryList(StateFilter.STARRED, EntrySource.Feed(9)))

        assertEquals(SyncResult.Success, container.sync())

        assertEquals(EntryList(StateFilter.STARRED), app.settings.settings.value.appList)
    }

    @Test
    fun `marking an entry read queues its delivery`() = runBlocking {
        stored()

        assertTrue(container.markRead(10))

        assertEquals(WorkInfo.State.ENQUEUED, pushInfos().single().state)
        assertEquals(ServiceResult.Success(Unit), container.deliverChanges())
        assertEquals(listOf(StateRequest(StateChange.READ, listOf(10L))), app.server.stateRequests)
    }

    @Test
    fun `marking unread, starring and unstarring queue their delivery too`() = runBlocking {
        stored()

        assertTrue(container.markUnread(11))
        assertTrue(container.setStarred(10, true))
        assertTrue(container.setStarred(12, false))

        // One push per change, appended to the unique work: the first waits for the network, the others for it.
        assertEquals(
            listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.BLOCKED),
            pushInfos().map {
                it.state
            }.sorted(),
        )
        assertEquals(ServiceResult.Success(Unit), container.deliverChanges())
        assertEquals(
            listOf(
                StateRequest(StateChange.UNREAD, listOf(11L)),
                StateRequest(StateChange.STAR, listOf(10L)),
                StateRequest(StateChange.UNSTAR, listOf(12L)),
            ),
            app.server.stateRequests,
        )
    }

    @Test
    fun `a change that changes nothing queues nothing`() = runBlocking {
        stored()

        assertEquals(false, container.markRead(11))
        assertEquals(false, container.setStarred(99, true))

        assertEquals(emptyList<WorkInfo>(), pushInfos())
    }

    @Test
    fun `an entry is loaded with its blocks and follows its changes`() = runBlocking {
        stored()

        assertEquals(false, container.loadEntry(10).first()!!.entry.item.starred)
        container.setStarred(10, true)

        assertEquals(true, awaitValue(container.loadEntry(10)) { it!!.entry.item.starred }!!.entry.item.starred)
        assertEquals(null, container.loadEntry(99).first())
    }

    @Test
    fun `the entry list shows the remembered list with its title (Remembered list)`() = runBlocking {
        stored()
        val unread = awaitValue(container.entryListState) { it.entries.size == 2 }
        assertEquals(listOf(20L, 10L), unread.entries.map { it.itemId })

        val starred = EntryList(StateFilter.STARRED, EntrySource.Folder(5))
        container.showList(starred)

        assertEquals(starred, app.settings.settings.value.appList)
        val state = awaitValue(container.entryListState) { it.list == starred }
        assertEquals(ListTitle.Named("Comics"), state.title)
        assertEquals(listOf(12L), state.entries.map { it.itemId })
    }

    @Test
    fun `a widget without a stored list shows all unread entries, whatever list the app shows`() = runBlocking {
        stored()
        container.showList(EntryList(StateFilter.READ))

        val state = awaitValue(container.widgetState(7)) { it is WidgetState.Entries && it.entries.size == 2 }
        state as WidgetState.Entries
        assertEquals(EntryList.DEFAULT, state.list)
        assertEquals(ListTitle.AllFeeds, state.title)
        assertEquals(listOf(20L, 10L), state.entries.map { it.itemId })
    }

    @Test
    fun `each widget follows its own stored list (Two widgets, Header name, Reconfigure a widget)`() = runBlocking {
        stored()
        val starredOfComic = EntryList(StateFilter.STARRED, EntrySource.Feed(1))
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to starredOfComic))

        val starred = awaitValue(container.widgetState(7)) { it is WidgetState.Entries } as WidgetState.Entries
        assertEquals(ListTitle.Named("Example Comic"), starred.title)
        assertEquals(listOf(12L), starred.entries.map { it.itemId })
        val other = awaitValue(container.widgetState(8)) { it is WidgetState.Entries } as WidgetState.Entries
        assertEquals(listOf(20L, 10L), other.entries.map { it.itemId })

        container.configureWidget(7, EntryList(StateFilter.UNREAD, EntrySource.Feed(2)))
        val unread = awaitValue(container.widgetState(7)) {
            it is WidgetState.Entries && it.list.source == EntrySource.Feed(2)
        }
        assertEquals(listOf(20L), (unread as WidgetState.Entries).entries.map { it.itemId })
    }

    @Test
    fun `all widgets change when a stored list or one of the shown lists changes (Widget stays current)`() =
        runBlocking {
            stored()
            val starred = EntryList(StateFilter.STARRED)
            app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to starred))

            val first = awaitValue(container.allWidgets) { all -> all.states.values.all { it is WidgetState.Entries } }
            assertEquals(mapOf(7 to starred), first.lists)
            assertEquals(setOf(starred, EntryList.DEFAULT), first.states.keys)
            assertEquals(listOf(12L), (first.states.getValue(starred) as WidgetState.Entries).entries.map { it.itemId })

            container.setStarred(10, true)
            awaitValue(container.allWidgets) { all ->
                (all.states[starred] as? WidgetState.Entries)?.entries?.map { it.itemId } == listOf(12L, 10L)
            }

            container.configureWidget(8, starred)
            assertEquals(
                mapOf(7 to starred, 8 to starred),
                awaitValue(container.allWidgets) { it.lists.size == 2 }.lists,
            )
            assertEquals(setOf(starred, EntryList.DEFAULT), awaitValue(container.allWidgets) { true }.states.keys)
        }

    @Test
    fun `the configuration offers the stored sources and preselects the widget's list`() = runBlocking {
        stored()
        val starredOfComics = EntryList(StateFilter.STARRED, EntrySource.Folder(5))
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to starredOfComics))

        val config = awaitValue(container.widgetConfigState(7)) {
            it is WidgetConfigState.Choosing && it.sources.size == 4
        } as WidgetConfigState.Choosing
        assertEquals(starredOfComics, config.preselected)
        assertEquals(
            listOf(EntrySource.All, EntrySource.Folder(5), EntrySource.Feed(1), EntrySource.Feed(2)),
            config.sources.map { it.source },
        )
    }

    @Test
    fun `logout clears the account, the local data, the lists and the work, the widget logs out`() = runBlocking {
        container.loggedIn(TestApplication.CREDENTIALS)
        awaitTrue { syncInfos().single().state == WorkInfo.State.SUCCEEDED }
        container.showList(EntryList(StateFilter.STARRED))

        assertEquals(LogoutResult.LoggedOut, container.logout())

        assertEquals(AccountState.LoggedOut, container.account.state.value)
        assertEquals(null, app.credentialStore.stored)
        assertEquals(listOf(TestApplication.CREDENTIALS), app.loginService.revoked)
        assertEquals(EntryList.DEFAULT, app.settings.settings.value.appList)
        // The sync's resolution, the chosen list, and Logout's one reset: :app does not reset them again.
        assertEquals(3, app.settings.updates)
        assertEquals(WidgetState.LoggedOut, awaitValue(container.widgetState(7)) { it == WidgetState.LoggedOut })
        assertEquals(SyncStatus.Idle, awaitValue(container.syncController.status) { it == SyncStatus.Idle })
    }
}
