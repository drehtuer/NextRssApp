package de.drehtuer.nextrss.ui.entry

import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.StateFilter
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
import org.junit.Assert.assertTrue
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

    private fun stored() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic"), feed(2)),
                itemsToUpsert = listOf(item(10, 1, title = "Episode 42"), item(11, 1), item(20, 2, starred = true)),
            ),
        )
    }

    private fun unreadIds() = runBlocking { container.localStore.entryIds(EntryList.DEFAULT) }

    /** The shown entry's item, once it matches [predicate]. */
    private fun shown(vm: EntryViewModel, predicate: (Item) -> Boolean = { true }): Item =
        (awaitValue(vm.state) { it is EntryViewState.Shown && predicate(it.entry.entry.item) } as EntryViewState.Shown)
            .entry.entry.item

    @Test
    fun `an opened entry is shown, marked read and its delivery queued (Opening an unread entry)`() {
        stored()

        val vm = EntryViewModel(container, 10, EntryList.DEFAULT)

        assertEquals("Episode 42", shown(vm).title)
        awaitTrue { unreadIds() == listOf(20L, 11L) }
        awaitTrue {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.PUSH_CHANGES).get().isNotEmpty()
        }
        // It stays displayed although it left the unread list, now with its read state.
        shown(vm) { !it.unread }
    }

    @Test
    fun `an entry opened from a widget's list is marked read too (Tap entry in widget)`() {
        stored()

        val vm = EntryViewModel(container, 20, EntryList(StateFilter.STARRED, EntrySource.Feed(2)))

        shown(vm)
        awaitTrue { unreadIds() == listOf(11L, 10L) }
    }

    @Test
    fun `an entry that is not in the list it was opened from is shown and marked read`() {
        stored()

        val vm = EntryViewModel(container, 10, EntryList(StateFilter.STARRED))

        shown(vm)
        awaitTrue { unreadIds() == listOf(20L, 11L) }
    }

    @Test
    fun `the shown entry follows its changes, such as a star (Star and unstar)`() = runBlocking<Unit> {
        stored()
        val vm = EntryViewModel(container, 10, EntryList.DEFAULT)
        shown(vm)

        container.setStarred(10, true)

        assertTrue(shown(vm) { it.starred }.starred)
    }

    @Test
    fun `an entry that is not stored is missing (Entry no longer available)`() {
        val vm = EntryViewModel(container, 99, EntryList.DEFAULT)
        awaitValue(vm.state) { it == EntryViewState.Missing }
    }
}
