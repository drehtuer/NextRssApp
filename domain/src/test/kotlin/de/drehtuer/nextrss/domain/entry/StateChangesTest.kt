package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/** The use cases that change an entry's state on the device (feed-sync "State change queue"). */
class StateChangesTest {
    private val store = FakeLocalStore()
    private val now = { java.time.Instant.ofEpochSecond(5_000) }
    private var changed = 0
    private val onChanged: suspend () -> Unit = { changed++ }

    @BeforeEach
    fun entries() = runTest {
        store.apply(
            SyncPlan(
                listOf(feed(1)),
                itemsToUpsert = listOf(item(10, 1), item(11, 1, unread = false), item(12, 1, starred = true)),
            ),
        )
    }

    private suspend fun stored(itemId: Long) = store.entry(itemId).first()!!.item

    @Nested
    inner class MarkReadCase {
        private val markRead = MarkRead(store, now, onChanged)

        @Test
        fun `the entry leaves the unread entries and a READ op is queued (entry-view Opening an unread entry)`() =
            runTest {
                assertTrue(markRead(10))
                assertEquals(listOf(12L), store.entries(EntryList()).first().map { it.itemId })
                assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 5_000)), store.all())
                assertEquals(1, changed)
            }

        @Test
        fun `an entry that is already read is not changed and nothing runs`() = runTest {
            assertFalse(markRead(11))
            assertEquals(emptyList<Nothing>(), store.all())
            assertEquals(0, changed)
        }

        @Test
        fun `an entry that is no longer stored is not changed and nothing runs`() = runTest {
            assertFalse(markRead(99))
            assertEquals(0, changed)
        }
    }

    @Nested
    inner class MarkUnreadCase {
        private val markUnread = MarkUnread(store, now, onChanged)

        @Test
        fun `a read entry becomes unread and the change is queued (entry-view Mark unread and go back)`() = runTest {
            assertTrue(markUnread(11))
            assertTrue(stored(11).unread)
            assertEquals(listOf(PendingOp(11, PendingOp.Kind.READ, value = false, createdAt = 5_000)), store.all())
            assertEquals(1, changed)
        }

        @Test
        fun `an entry that is already unread is not changed and nothing runs`() = runTest {
            assertFalse(markUnread(10))
            assertEquals(0, changed)
        }

        @Test
        fun `an entry that is no longer stored is not changed and nothing runs`() = runTest {
            assertFalse(markUnread(99))
            assertEquals(0, changed)
        }
    }

    @Nested
    inner class SetStarredCase {
        private val setStarred = SetStarred(store, now, onChanged)

        @Test
        fun `starring an entry stars it and queues the change (entry-view Star an entry)`() = runTest {
            assertTrue(setStarred(10, starred = true))
            assertTrue(stored(10).starred)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.STARRED, value = true, createdAt = 5_000)), store.all())
            assertEquals(1, changed)
        }

        @Test
        fun `unstarring an entry unstars it and queues the change (entry-view Unstar an entry)`() = runTest {
            assertTrue(setStarred(12, starred = false))
            assertFalse(stored(12).starred)
            assertEquals(listOf(PendingOp(12, PendingOp.Kind.STARRED, value = false, createdAt = 5_000)), store.all())
            assertEquals(1, changed)
        }

        @Test
        fun `setting the star an entry already has changes nothing and nothing runs`() = runTest {
            assertFalse(setStarred(12, starred = true))
            assertFalse(setStarred(10, starred = false))
            assertEquals(0, changed)
        }

        @Test
        fun `an entry that is no longer stored is not changed and nothing runs`() = runTest {
            assertFalse(setStarred(99, starred = true))
            assertEquals(0, changed)
        }
    }
}
