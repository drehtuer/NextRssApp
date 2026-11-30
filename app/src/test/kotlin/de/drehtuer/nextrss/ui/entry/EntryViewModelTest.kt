package de.drehtuer.nextrss.ui.entry

import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.sync.SyncController
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EntryViewModelTest {
    private val app = TestApplication.current
    private val container = app.container

    @Before
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun `an opened entry is shown, marked read and its delivery queued (Opening an unread entry)`() = runBlocking<Unit> {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(SyncPlan(listOf(feed(1, "Example Comic")), itemsToUpsert = listOf(item(10, 1, title = "Episode 42"), item(11, 1))))

        val vm = EntryViewModel(container, 10)

        val shown = awaitValue(vm.state) { it is EntryViewState.Shown } as EntryViewState.Shown
        assertEquals("Episode 42", shown.entry.entry.item.title)
        assertEquals(listOf(11L), container.localStore.unreadEntries().first().map { it.itemId })
        awaitTrue { WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.PUSH_READS).get().isNotEmpty() }
        // It stays displayed although it is read.
        assertIs<EntryViewState.Shown>(vm.state.value)
    }

    @Test
    fun `an entry that is not stored is missing (Entry no longer available)`() {
        val vm = EntryViewModel(container, 99)
        awaitValue(vm.state) { it == EntryViewState.Missing }
    }
}
