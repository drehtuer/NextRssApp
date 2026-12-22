package de.drehtuer.nextrss.ui.entry

import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent
import de.drehtuer.nextrss.domain.entry.ImmersiveState
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.sync.SyncController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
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

    /** Unread 12, 11, 10 of feed 1 (newest first) and the starred unread 20 of feed 2. */
    private fun stored() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic"), feed(2)),
                itemsToUpsert = listOf(
                    item(10, 1, title = "Episode 42", pubDate = 300),
                    item(11, 1, pubDate = 400),
                    item(12, 1, pubDate = 500),
                    item(20, 2, pubDate = 100, starred = true),
                ),
            ),
        )
    }

    private fun unreadIds() = runBlocking { container.localStore.entryIds(EntryList.DEFAULT) }

    private fun open(itemId: Long, list: EntryList = EntryList.DEFAULT, saved: SavedStateHandle = SavedStateHandle()) =
        EntryViewModel(container, saved, itemId, list)

    private fun pages(vm: EntryViewModel): PagerSnapshot = awaitValue(vm.pages) { it != null }!!

    /** The item shown on the page of [itemId], once it matches [predicate]. */
    private fun shown(vm: EntryViewModel, itemId: Long, predicate: (Item) -> Boolean = { true }): Item = (
        awaitValue(vm.page(itemId)) {
            it is EntryViewState.Shown && predicate(it.entry.entry.item)
        } as EntryViewState.Shown
        )
        .entry.entry.item

    @Test
    fun `the pages are the list's entries at opening, starting at the opened one (Swipe to the next entry)`() {
        stored()
        assertEquals(PagerSnapshot(listOf(12, 11, 10, 20), 1), pages(open(11)))
    }

    @Test
    fun `nothing is marked read before a page settles`() {
        stored()
        pages(open(11))
        assertEquals(listOf(12L, 11L, 10L, 20L), unreadIds())
    }

    @Test
    fun `the settled page is shown, marked read and its delivery queued (Opening an unread entry)`() {
        stored()
        val vm = open(10)
        val start = pages(vm).startPage

        vm.onSettled(start)

        assertEquals("Episode 42", shown(vm, 10).title)
        awaitTrue { unreadIds() == listOf(12L, 11L, 20L) }
        awaitTrue {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.PUSH_CHANGES).get().isNotEmpty()
        }
        // It stays displayed although it left the unread list, now with its read state.
        shown(vm, 10) { !it.unread }
    }

    @Test
    fun `swiping marks the entry swiped to and keeps the pages (Swiping to an unread entry)`() {
        stored()
        val vm = open(12)
        vm.onSettled(0)
        vm.onSettled(1)

        awaitTrue { unreadIds() == listOf(10L, 20L) }
        assertEquals(PagerSnapshot(listOf(12, 11, 10, 20), 0), vm.pages.value)
    }

    @Test
    fun `an entry opened from a widget's list pages through that list (Opened from a widget)`() {
        stored()
        val vm = open(20, EntryList(StateFilter.STARRED, EntrySource.Feed(2)))

        assertEquals(PagerSnapshot(listOf(20), 0), pages(vm))
        vm.onSettled(0)
        awaitTrue { unreadIds() == listOf(12L, 11L, 10L) }
    }

    @Test
    fun `an entry that is not in the list it was opened from is shown on its own and marked read`() {
        stored()
        val vm = open(10, EntryList(StateFilter.STARRED))

        assertEquals(PagerSnapshot(listOf(10), 0), pages(vm))
        vm.onSettled(0)
        awaitTrue { unreadIds() == listOf(12L, 11L, 20L) }
    }

    @Test
    fun `the shown entry follows its changes, such as a star (Star and unstar)`() = runBlocking<Unit> {
        stored()
        val vm = open(10)
        shown(vm, 10)

        container.setStarred(10, true)

        assertTrue(shown(vm, 10) { it.starred }.starred)
    }

    @Test
    fun `a page's state is shared while it is shown`() {
        stored()
        val vm = open(10)
        assertTrue(vm.page(10) === vm.page(10))
    }

    @Test
    fun `an entry that is not stored is missing (Entry no longer available)`() {
        val vm = open(99)
        assertEquals(PagerSnapshot(listOf(99), 0), pages(vm))
        awaitValue(vm.page(99)) { it == EntryViewState.Missing }
    }

    @Test
    fun `the pages are kept in the saved state`() {
        stored()
        val saved = SavedStateHandle()
        pages(open(11, saved = saved))

        assertArrayEquals(longArrayOf(12, 11, 10, 20), saved[EntryViewModel.ITEM_IDS])
        assertEquals(1, saved.get<Int>(EntryViewModel.START_PAGE))
        assertArrayEquals(longArrayOf(), saved[EntryViewModel.KEPT_UNREAD])
    }

    @Test
    fun `after process death the saved pages and kept entries are restored, not taken again`() {
        stored()
        val saved = SavedStateHandle(
            mapOf(
                EntryViewModel.ITEM_IDS to longArrayOf(11, 10),
                EntryViewModel.START_PAGE to 1,
                EntryViewModel.KEPT_UNREAD to longArrayOf(10),
            ),
        )
        val vm = open(10, saved = saved)

        assertEquals(PagerSnapshot(listOf(11, 10), 1), pages(vm))
        vm.onSettled(1)
        vm.onSettled(0)
        // 10 was kept unread before the process died; 11 is marked read.
        awaitTrue { unreadIds() == listOf(12L, 10L, 20L) }
    }

    @Test
    fun `marking unread keeps the entry unread while swiping back to it (Swiping back to an entry marked unread)`() {
        stored()
        val saved = SavedStateHandle()
        val vm = open(12, saved = saved)
        vm.onSettled(0)
        awaitTrue { unreadIds() == listOf(11L, 10L, 20L) }

        vm.markUnread(12)
        awaitTrue { unreadIds() == listOf(12L, 11L, 10L, 20L) }
        vm.onSettled(1)
        vm.onSettled(0)

        awaitTrue { unreadIds() == listOf(12L, 10L, 20L) }
        assertArrayEquals(longArrayOf(12), saved[EntryViewModel.KEPT_UNREAD])
    }

    @Test
    fun `starring and unstarring change the entry and the starred list (Star an entry, Unstar an entry)`() {
        stored()
        val vm = open(10)
        val starred = EntryList(StateFilter.STARRED)

        vm.setStarred(10, true)
        awaitTrue { runBlocking { container.localStore.entryIds(starred) } == listOf(10L, 20L) }
        assertTrue(shown(vm, 10) { it.starred }.starred)

        vm.setStarred(10, false)
        awaitTrue { runBlocking { container.localStore.entryIds(starred) } == listOf(20L) }
    }

    @Test
    fun `immersive mode starts off when the preference is off`() {
        stored()
        val vm = open(10)
        pages(vm)
        assertEquals(ImmersiveState.OFF, vm.immersive.value)
    }

    @Test
    fun `immersive mode starts hidden when the preference is on (App restarted)`() {
        stored()
        app.settings.settings.value = ReaderSettings(immersive = true)
        val vm = open(10)
        pages(vm)
        assertEquals(ImmersiveState.HIDDEN, vm.immersive.value)
    }

    @Test
    fun `toggling immersive mode stores the preference (Turn immersive mode on, Turn immersive mode off)`() {
        stored()
        val vm = open(10)
        pages(vm)

        vm.onImmersive(ImmersiveEvent.TOGGLE)
        assertEquals(ImmersiveState.HIDDEN, vm.immersive.value)
        awaitValue(app.settings.settings) { it.immersive }

        vm.onImmersive(ImmersiveEvent.TOGGLE)
        assertEquals(ImmersiveState.OFF, vm.immersive.value)
        awaitValue(app.settings.settings) { !it.immersive }
    }

    @Test
    fun `a tap shows the controls and a scroll hides them, without touching the preference (Show the controls)`() {
        stored()
        app.settings.settings.value = ReaderSettings(immersive = true)
        val vm = open(10)
        pages(vm)
        val updates = app.settings.updates

        vm.onImmersive(ImmersiveEvent.TAP_CONTENT)
        assertEquals(ImmersiveState.SHOWN, vm.immersive.value)
        vm.onImmersive(ImmersiveEvent.SCROLL)
        assertEquals(ImmersiveState.HIDDEN, vm.immersive.value)
        assertEquals(updates, app.settings.updates)
    }
}
