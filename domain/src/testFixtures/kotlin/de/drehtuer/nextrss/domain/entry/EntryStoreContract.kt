package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.LocalData
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** The stores the app keeps its local data in, implemented by the same database. */
class LocalStores(val entries: EntryStore, val pending: PendingOpStore, val local: LocalData)

/**
 * The behaviour every implementation of the local stores must have: the in-memory fake and the Room implementation
 * run the same cases (tasks.md 4.1, 6.2). Only kotlin.test assertions are used, so JUnit 4 and 5 can both run it.
 */
object EntryStoreContract {
    class Case(val name: String, val check: suspend (LocalStores) -> Unit) {
        override fun toString() = name
    }

    private val feedA = feed(1, "Feed A")
    private val feedB = feed(2, "Feed B")

    private suspend fun LocalStores.listed() = entries.unreadEntries().first()

    val cases: List<Case> = listOf(
        Case("an empty store has nothing") { s ->
            assertEquals(emptyList(), s.listed())
            assertEquals(emptySet(), s.entries.feedIds())
            assertEquals(emptySet(), s.entries.itemIds())
            assertEquals(emptyList(), s.pending.all())
        },
        Case("applied entries are listed newest first with their feed titles") { s ->
            s.entries.apply(
                SyncPlan(
                    feedsToUpsert = listOf(feedA, feedB),
                    itemsToUpsert = listOf(
                        item(10, feedA.id, pubDate = 1000),
                        item(20, feedB.id, pubDate = 900, title = null),
                        item(30, feedB.id, pubDate = 1100),
                        item(40, feedA.id, pubDate = 1000),
                    ),
                ),
            )
            assertEquals(
                listOf(
                    EntrySummary(30, "Item 30", "Feed B", 1100),
                    EntrySummary(40, "Item 40", "Feed A", 1000),
                    EntrySummary(10, "Item 10", "Feed A", 1000),
                    EntrySummary(20, null, "Feed B", 900),
                ),
                s.listed(),
            )
            assertEquals(setOf(1L, 2L), s.entries.feedIds())
            assertEquals(setOf(10L, 20L, 30L, 40L), s.entries.itemIds())
        },
        Case("an entry has its whole item and its feed title") { s ->
            val full = item(
                10, feedA.id, title = "T", body = "<p>b</p>", url = "https://a.example.org/10", author = "Ann",
                enclosureMime = "image/png", enclosureLink = "https://a.example.org/10.png", starred = true,
            )
            s.entries.apply(SyncPlan(feedsToUpsert = listOf(feedA), itemsToUpsert = listOf(full)))
            assertEquals(Entry(full, "Feed A"), s.entries.entry(10))
            assertNull(s.entries.entry(99))
        },
        Case("upserting replaces stored feeds and items") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id, title = "old"))))
            s.entries.apply(SyncPlan(listOf(feedA.copy(title = "Renamed")), itemsToUpsert = listOf(item(10, feedA.id, title = "new"))))
            assertEquals(listOf(EntrySummary(10, "new", "Renamed", item(10, 1).pubDate)), s.listed())
        },
        Case("upserting a feed on its own keeps its items") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id))))
            s.entries.apply(SyncPlan(feedsToUpsert = listOf(feedA.copy(title = "Renamed"))))
            assertEquals(setOf(10L), s.entries.itemIds())
        },
        Case("many items can be deleted at once") { s ->
            val ids = (1L..1500L)
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = ids.map { item(it, feedA.id) }))
            s.entries.apply(SyncPlan(itemIdsToDelete = ids.toSet() - 1500L))
            assertEquals(setOf(1500L), s.entries.itemIds())
        },
        Case("deleted items are gone") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id), item(11, feedA.id))))
            s.entries.apply(SyncPlan(itemIdsToDelete = setOf(10)))
            assertEquals(setOf(11L), s.entries.itemIds())
            assertNull(s.entries.entry(10))
        },
        Case("deleting a feed deletes its items") { s ->
            s.entries.apply(SyncPlan(listOf(feedA, feedB), itemsToUpsert = listOf(item(10, feedA.id), item(20, feedB.id))))
            s.entries.apply(SyncPlan(feedIdsToDelete = setOf(feedA.id)))
            assertEquals(setOf(2L), s.entries.feedIds())
            assertEquals(setOf(20L), s.entries.itemIds())
        },
        Case("marking an item read removes it and queues a READ op") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id), item(11, feedA.id))))
            assertTrue(s.entries.markRead(10, at = 500))
            assertEquals(listOf(11L), s.listed().map { it.itemId })
            assertEquals(listOf(PendingOp(10, PendingOp.Op.READ, 500)), s.pending.all())
            assertEquals(setOf(10L), s.pending.pendingItemIds())
        },
        Case("marking an item read that is not stored changes nothing") { s ->
            assertFalse(s.entries.markRead(10, at = 500))
            assertEquals(emptyList(), s.pending.all())
        },
        Case("a later op for the same item replaces the earlier one") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id))))
            s.entries.markRead(10, at = 500)
            s.entries.apply(SyncPlan(itemsToUpsert = listOf(item(10, feedA.id))))
            s.entries.markRead(10, at = 600)
            assertEquals(listOf(PendingOp(10, PendingOp.Op.READ, 600)), s.pending.all())
        },
        Case("pending ops come oldest first, and removing them keeps ops queued later") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = (10L..12L).map { item(it, feedA.id) }))
            s.entries.markRead(11, at = 700)
            s.entries.markRead(10, at = 600)
            s.entries.markRead(12, at = 800)
            val delivered = s.pending.all()
            assertEquals(listOf(10L, 11L, 12L), delivered.map { it.itemId })

            s.entries.apply(SyncPlan(itemsToUpsert = listOf(item(10, feedA.id))))
            s.entries.markRead(10, at = 900)
            s.pending.remove(delivered)
            assertEquals(listOf(PendingOp(10, PendingOp.Op.READ, 900)), s.pending.all())
        },
        Case("the list emits again when the entries change") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id))))
            coroutineScope {
                val emissions = Channel<List<EntrySummary>>(Channel.UNLIMITED)
                val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                    s.entries.unreadEntries().collect { emissions.send(it) }
                }
                withTimeout(5_000) {
                    assertEquals(listOf(10L), emissions.receive().map { it.itemId })
                    s.entries.markRead(10, at = 500)
                    assertEquals(emptyList(), emissions.receive())
                }
                collector.cancel()
            }
        },
        Case("clearing removes feeds, items and queued ops") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id), item(11, feedA.id))))
            s.entries.markRead(10, at = 500)
            s.local.clear()
            assertEquals(emptySet(), s.entries.feedIds())
            assertEquals(emptySet(), s.entries.itemIds())
            assertEquals(emptyList(), s.pending.all())
        },
    )
}
