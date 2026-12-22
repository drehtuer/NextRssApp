package de.drehtuer.nextrss.ui.entries

import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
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
}
