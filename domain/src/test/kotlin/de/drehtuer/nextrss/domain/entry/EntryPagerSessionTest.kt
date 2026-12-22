package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** entry-view "Swipe between entries" and "Mark read on open", from the pager's side. */
class EntryPagerSessionTest {
    private val store = FakeLocalStore()
    private var changes = 0
    private val now = { java.time.Instant.ofEpochSecond(9_000) }
    private val markRead = MarkRead(store, now) { changes++ }
    private val markUnread = MarkUnread(store, now) { changes++ }
    private val unreadList = EntryList()
    private val comics = folder(5, "Comics")

    @BeforeEach
    fun entries() = runTest {
        store.apply(
            SyncPlan(
                listOf(feed(1, folderId = comics.id), feed(2)),
                // Newest first: 14, 13, 12, 11, 10; 13 is read, 20 belongs to feed 2.
                itemsToUpsert = (10L..14L).map { item(it, 1, unread = it != 13L) } + item(20, 2, pubDate = 1),
                foldersToUpsert = listOf(comics),
            ),
        )
    }

    private suspend fun open(itemId: Long, list: EntryList = unreadList) =
        EntryPagerSession.open(store, list, itemId, markRead, markUnread)

    private suspend fun unread(itemId: Long) = store.entry(itemId).first()!!.item.unread

    @Nested
    inner class Snapshot {
        @Test
        fun `the pager swipes through the list the entry was opened from, in its order`() = runTest {
            val session = open(12)
            assertEquals(PagerSnapshot(listOf(14L, 12L, 11L, 10L, 20L), startPage = 1), session.snapshot)
            assertEquals(5, session.pageCount)
        }

        @Test
        fun `the next page of the second entry is the third entry of the list (Swipe to the next entry)`() = runTest {
            val session = open(12)
            assertEquals(11L, session.itemIdAt(session.snapshot.startPage + 1))
        }

        @Test
        fun `an entry opened from a widget swipes through the widget's list (Opened from a widget)`() = runTest {
            val widgetList = EntryList(StateFilter.UNREAD, EntrySource.Folder(comics.id))
            assertEquals(listOf(14L, 12L, 11L, 10L), open(12, widgetList).snapshot.itemIds)
        }

        @Test
        fun `an entry that is not in its list any more is shown on its own`() = runTest {
            assertEquals(PagerSnapshot(listOf(13L), startPage = 0), open(13).snapshot)
        }

        @Test
        fun `reading while swiping does not change the pages (Entries read while swiping)`() = runTest {
            val session = open(14)
            session.onSettled(0)
            session.onSettled(1)
            session.onSettled(0)
            assertEquals(14L, session.itemIdAt(0))
            assertEquals(listOf(14L, 12L, 11L, 10L, 20L), session.snapshot.itemIds)
            assertEquals(listOf(11L, 10L, 20L), store.entryIds(unreadList))
        }

        @Test
        fun `there is no page after the last entry, so the last entry stays shown (End of the list)`() = runTest {
            val session = open(20)
            assertEquals(4, session.snapshot.startPage)
            assertNull(session.itemIdAt(5))
            assertNull(session.itemIdAt(-1))
            assertFalse(session.onSettled(5))
        }

        @Test
        fun `a snapshot needs its start entry`() {
            assertEquals(PagerSnapshot(listOf(3L, 2L, 1L), 2), pagerSnapshot(listOf(3, 2, 1), itemId = 1))
            assertEquals(PagerSnapshot(listOf(7L), 0), pagerSnapshot(listOf(3, 2, 1), itemId = 7))
            assertThrows<IllegalArgumentException> { PagerSnapshot(emptyList(), 0) }
            assertThrows<IllegalArgumentException> { PagerSnapshot(listOf(1), 1) }
            assertThrows<IllegalArgumentException> { PagerSnapshot(listOf(1), -1) }
        }
    }

    @Nested
    inner class MarkReadOnSettle {
        @Test
        fun `opening a session marks nothing until a page settles`() = runTest {
            open(12)
            assertTrue(unread(12))
            assertEquals(0, changes)
        }

        @Test
        fun `the settled page is marked read and stays shown (Opening an unread entry)`() = runTest {
            val session = open(12)
            assertTrue(session.onSettled(session.snapshot.startPage))
            assertFalse(unread(12))
            assertEquals(12L, session.itemIdAt(1))
            assertEquals(1, changes)
        }

        @Test
        fun `swiping to an unread entry marks it read (Swiping to an unread entry)`() = runTest {
            val session = open(12)
            session.onSettled(1)
            assertTrue(session.onSettled(2))
            assertFalse(unread(11))
        }

        @Test
        fun `only settled pages are marked, not their neighbours`() = runTest {
            val session = open(12)
            session.onSettled(1)
            assertTrue(unread(14))
            assertTrue(unread(11))
        }

        @Test
        fun `settling on a read entry changes nothing`() = runTest {
            val session = open(13)
            assertFalse(session.onSettled(0))
            assertEquals(0, changes)
        }
    }

    @Nested
    inner class KeptUnread {
        @Test
        fun `marking the open entry unread keeps it unread while it stays open (Mark unread and go back)`() = runTest {
            val session = open(12)
            session.onSettled(1)
            assertTrue(session.onMarkUnread(12))
            assertTrue(unread(12))
            assertEquals(setOf(12L), session.keptUnread)
        }

        @Test
        fun `an entry marked unread is not marked read again when the user swipes back to it`() = runTest {
            val session = open(12)
            session.onSettled(1)
            session.onMarkUnread(12)
            session.onSettled(2)
            assertFalse(session.onSettled(1))
            assertTrue(unread(12))
            assertFalse(unread(11))
        }

        @Test
        fun `an entry that is already unread is kept unread too, without a change`() = runTest {
            val session = open(12)
            assertFalse(session.onMarkUnread(12))
            assertFalse(session.onSettled(1))
            assertTrue(unread(12))
            assertEquals(0, changes)
        }

        @Test
        fun `a restored session keeps its pages and the entries kept unread`() = runTest {
            val session =
                EntryPagerSession(PagerSnapshot(listOf(12L, 11L), 0), markRead, markUnread, keptUnread = setOf(12L))
            assertFalse(session.onSettled(0))
            assertTrue(unread(12))
            assertTrue(session.onSettled(1))
            assertEquals(setOf(12L), session.keptUnread)
        }

        @Test
        fun `keeping unread is per session, a new session marks the entry read again`() = runTest {
            val first = open(12)
            first.onSettled(1)
            first.onMarkUnread(12)

            val second = open(12)
            assertEquals(emptySet<Nothing>(), second.keptUnread)
            assertTrue(second.onSettled(second.snapshot.startPage))
            assertFalse(unread(12))
        }
    }
}
