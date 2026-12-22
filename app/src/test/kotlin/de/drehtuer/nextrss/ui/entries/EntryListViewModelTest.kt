package de.drehtuer.nextrss.ui.entries

import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.sync.SyncController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EntryListViewModelTest {
    private val app = TestApplication.current

    @Before
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun `the list shows the stored entries without network (Opening the app offline)`() = runBlocking {
        app.container.account.loggedIn(TestApplication.CREDENTIALS)
        app.container.localStore.apply(
            SyncPlan(listOf(feed(1, "Example Comic")), itemsToUpsert = listOf(item(10, 1, title = "Episode 42"))),
        )
        app.server.failure = de.drehtuer.nextrss.domain.service.ServiceError.Connectivity

        val vm = EntryListViewModel(app.container)

        val state = awaitValue(vm.state) { it != null && it.entries.isNotEmpty() }!!
        assertEquals(listOf("Episode 42"), state.entries.map { it.title })
    }

    @Test
    fun `refreshing requests a sync and the new entries appear (New entries after refresh)`() = runBlocking {
        app.container.account.loggedIn(TestApplication.CREDENTIALS)
        app.server.feeds = listOf(feed(1))
        app.server.items = listOf(item(10, 1), item(11, 1))
        val vm = EntryListViewModel(app.container)

        vm.refresh()

        awaitTrue { WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.SYNC).get().isNotEmpty() }
        assertEquals(listOf(11L, 10L), awaitValue(vm.state) { it?.entries?.size == 2 }!!.entries.map { it.itemId })
    }

    private fun storedComics() = runBlocking {
        app.container.account.loggedIn(TestApplication.CREDENTIALS)
        app.container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic", folderId = 5), feed(2, "Other Comic", folderId = 5), feed(3, "News")),
                itemsToUpsert = listOf(
                    item(10, 1, title = "Comic unread", pubDate = 300),
                    item(11, 2, title = "Comic starred", pubDate = 200, unread = false, starred = true),
                    item(12, 3, title = "News starred", pubDate = 100, starred = true),
                ),
                foldersToUpsert = listOf(folder(5, "Comics")),
            ),
        )
    }

    @Test
    fun `the sources come with their unread counts (Counts in the drawer)`() {
        storedComics()
        val vm = EntryListViewModel(app.container)

        val rows = awaitValue(vm.sources) { it != null }!!.rows

        assertEquals(
            listOf(
                ListTitle.AllFeeds to 2,
                ListTitle.Named("Comics") to 1,
                ListTitle.Named("Example Comic") to 1,
                ListTitle.Named("Other Comic") to 0,
                ListTitle.Named("News") to 1,
            ),
            rows.map { it.title to it.unreadCount },
        )
    }

    @Test
    fun `choosing a folder shows its entries with the same filter (Open a folder)`() {
        storedComics()
        val vm = EntryListViewModel(app.container)

        vm.chooseSource(EntrySource.Folder(5))

        val state = awaitValue(vm.state) { it?.list?.source == EntrySource.Folder(5) }!!
        assertEquals(ListTitle.Named("Comics"), state.title)
        assertEquals(StateFilter.UNREAD, state.list.state)
        assertEquals(
            listOf("Comic unread"),
            awaitValue(vm.state) {
                it?.title == ListTitle.Named("Comics")
            }!!.entries.map { it.title },
        )
    }

    @Test
    fun `choosing Starred keeps the source (Switch to starred)`() {
        storedComics()
        val vm = EntryListViewModel(app.container)
        vm.chooseSource(EntrySource.Folder(5))

        vm.chooseFilter(StateFilter.STARRED)

        val state = awaitValue(vm.state) { it?.list == EntryList(StateFilter.STARRED, EntrySource.Folder(5)) }!!
        assertEquals(listOf("Comic starred"), state.entries.map { it.title })
    }

    @Test
    fun `the chosen list is remembered by a new ViewModel (Reopening the app)`() {
        storedComics()
        EntryListViewModel(app.container).run {
            chooseSource(EntrySource.Folder(5))
            chooseFilter(StateFilter.STARRED)
        }
        val chosen = EntryList(StateFilter.STARRED, EntrySource.Folder(5))
        awaitValue(app.settings.settings) { it.appList == chosen }

        val recreated = EntryListViewModel(app.container)

        val state = awaitValue(recreated.state) { it != null && it.entries.isNotEmpty() }!!
        assertEquals(chosen, state.list)
        assertEquals(listOf("Comic starred"), state.entries.map { it.title })
    }
}
