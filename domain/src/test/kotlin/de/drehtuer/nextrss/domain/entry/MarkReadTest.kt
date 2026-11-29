package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MarkReadTest {
    private val store = FakeLocalStore()
    private var notified = 0
    private val markRead = MarkRead(store, now = { Instant.ofEpochSecond(5_000) }, onMarked = { notified++ })

    @Test
    fun `the entry leaves the unread entries and a READ op is queued (feed-sync Read-mark queue)`() = runTest {
        store.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1), item(11, 1))))

        assertTrue(markRead(10))

        assertEquals(listOf(11L), store.unreadEntries().first().map { it.itemId })
        assertEquals(listOf(PendingOp(10, PendingOp.Op.READ, 5_000)), store.all())
    }

    @Test
    fun `after marking, delivery and the widget are notified`() = runTest {
        store.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1))))
        markRead(10)
        assertEquals(1, notified)
    }

    @Test
    fun `an entry that is no longer stored is not marked and nothing is notified`() = runTest {
        assertFalse(markRead(10))
        assertEquals(emptyList(), store.all())
        assertEquals(0, notified)
    }
}
