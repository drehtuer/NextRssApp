package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.LocalData
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** The stores the app keeps its local data in, implemented by the same database. */
class LocalStores(val entries: EntryStore, val pending: PendingOpStore, val local: LocalData)

/**
 * The behaviour every implementation of the local stores must have: the in-memory fake and the Room implementation
 * run the same cases. [cases] is everything: the store itself ([storeCases]), the entry-filters rules that the Room
 * query must share with [EntryList.matches] ([filterCases], design.md §1) and the state change queue ([queueCases],
 * design.md §3). Only kotlin.test assertions are used, so JUnit 4 and 5 can both run it:
 *
 * ```
 * EntryStoreContract.cases.forEach { case -> runTest { case.check(LocalStores(store, store, store)) } }
 * ```
 *
 * Every case needs a fresh, empty store.
 */
object EntryStoreContract {
    class Case(val name: String, val check: suspend (LocalStores) -> Unit) {
        override fun toString() = name
    }

    private val comics = folder(5, "Comics")
    private val news = folder(6, "News")
    private val feedA = feed(1, "Feed A", folderId = comics.id)
    private val feedB = feed(2, "Feed B", folderId = comics.id)
    private val feedC = feed(3, "Feed C")

    private val allUnread = EntryList()

    private suspend fun LocalStores.listed(list: EntryList = allUnread) = entries.entries(list).first()

    private suspend fun LocalStores.listedIds(list: EntryList = allUnread) = listed(list).map { it.itemId }

    private suspend fun LocalStores.stored(itemId: Long) = entries.entry(itemId).first()?.item

    private suspend fun LocalStores.feedIds() = entries.feeds().first().map { it.id }.toSet()

    /** Feeds A and B in the folder Comics, feed C without a folder. */
    private suspend fun LocalStores.subscriptions(vararg items: Item) = entries.apply(
        SyncPlan(listOf(feedA, feedB, feedC), itemsToUpsert = items.toList(), foldersToUpsert = listOf(comics)),
    )

    /** Collects [flow] while [block] runs and hands it the emissions. */
    private suspend fun <T> observing(flow: Flow<T>, block: suspend (Channel<T>) -> Unit) = coroutineScope {
        val emissions = Channel<T>(Channel.UNLIMITED)
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { flow.collect { emissions.send(it) } }
        withTimeout(5_000) { block(emissions) }
        collector.cancel()
    }

    val storeCases: List<Case> = listOf(
        Case("an empty store has nothing") { s ->
            assertEquals(emptyList(), s.listed())
            assertEquals(emptyList(), s.entries.entryIds(allUnread))
            assertEquals(emptyList(), s.entries.folders().first())
            assertEquals(emptyList(), s.entries.feeds().first())
            assertEquals(emptyMap(), s.entries.unreadCounts().first())
            assertEquals(emptySet(), s.entries.itemIds())
            assertEquals(emptyList(), s.pending.all())
        },
        Case("applied entries are listed newest first with their feed titles and state") { s ->
            s.entries.apply(
                SyncPlan(
                    feedsToUpsert = listOf(feedA, feedB),
                    itemsToUpsert = listOf(
                        item(10, feedA.id, pubDate = 1000),
                        item(20, feedB.id, pubDate = 900, title = null, starred = true),
                        item(30, feedB.id, pubDate = 1100),
                        item(40, feedA.id, pubDate = 1000),
                    ),
                ),
            )
            assertEquals(
                listOf(
                    EntrySummary(30, "Item 30", "Feed B", 1100, unread = true, starred = false),
                    EntrySummary(40, "Item 40", "Feed A", 1000, unread = true, starred = false),
                    EntrySummary(10, "Item 10", "Feed A", 1000, unread = true, starred = false),
                    EntrySummary(20, null, "Feed B", 900, unread = true, starred = true),
                ),
                s.listed(),
            )
            assertEquals(setOf(1L, 2L), s.feedIds())
            assertEquals(setOf(10L, 20L, 30L, 40L), s.entries.itemIds())
        },
        Case("an entry has its whole item and its feed title") { s ->
            val full = item(
                10, feedA.id, title = "T", body = "<p>b</p>", url = "https://a.example.org/10", author = "Ann",
                enclosureMime = "image/png", enclosureLink = "https://a.example.org/10.png",
                unread = false, starred = true,
            )
            s.entries.apply(SyncPlan(feedsToUpsert = listOf(feedA), itemsToUpsert = listOf(full)))
            assertEquals(Entry(full, "Feed A"), s.entries.entry(10).first())
            assertNull(s.entries.entry(99).first())
        },
        Case("an entry emits again when it changes") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id))))
            observing(s.entries.entry(10)) { emissions ->
                assertEquals(false, emissions.receive()?.item?.starred)
                s.entries.setStarred(10, starred = true, at = 500)
                assertEquals(true, emissions.receive()?.item?.starred)
                s.entries.apply(SyncPlan(itemIdsToDelete = setOf(10)))
                assertNull(emissions.receive())
            }
        },
        Case("applied folders and feeds are listed with their names and folders") { s ->
            s.subscriptions()
            assertEquals(setOf(comics), s.entries.folders().first().toSet())
            assertEquals(setOf(feedA, feedB, feedC), s.entries.feeds().first().toSet())
        },
        Case("upserting replaces stored folders, feeds and items") { s ->
            s.entries.apply(
                SyncPlan(
                    listOf(feedA),
                    itemsToUpsert = listOf(item(10, feedA.id, title = "old")),
                    foldersToUpsert = listOf(comics),
                ),
            )
            s.entries.apply(
                SyncPlan(
                    listOf(feedA.copy(title = "Renamed", folderId = news.id)),
                    itemsToUpsert = listOf(item(10, feedA.id, title = "new", unread = false, starred = true)),
                    foldersToUpsert = listOf(comics.copy(name = "Webcomics"), news),
                ),
            )
            assertEquals(
                listOf(EntrySummary(10, "new", "Renamed", item(10, 1).pubDate, unread = false, starred = true)),
                s.listed(EntryList(StateFilter.STARRED)),
            )
            assertEquals(setOf(comics.copy(name = "Webcomics"), news), s.entries.folders().first().toSet())
            assertEquals(listOf(feedA.copy(title = "Renamed", folderId = news.id)), s.entries.feeds().first())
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
            assertNull(s.entries.entry(10).first())
        },
        Case("deleting a feed deletes its items") { s ->
            s.entries.apply(
                SyncPlan(listOf(feedA, feedB), itemsToUpsert = listOf(item(10, feedA.id), item(20, feedB.id))),
            )
            s.entries.apply(SyncPlan(feedIdsToDelete = setOf(feedA.id)))
            assertEquals(setOf(2L), s.feedIds())
            assertEquals(setOf(20L), s.entries.itemIds())
        },
        Case("deleting a folder keeps its feeds, which Nextcloud removes itself") { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.apply(SyncPlan(folderIdsToDelete = setOf(comics.id)))
            assertEquals(emptyList(), s.entries.folders().first())
            assertEquals(setOf(1L, 2L, 3L), s.feedIds())
            assertEquals(setOf(10L), s.entries.itemIds())
        },
        Case("the list emits again when the entries change") { s ->
            s.entries.apply(SyncPlan(listOf(feedA), itemsToUpsert = listOf(item(10, feedA.id))))
            observing(s.entries.entries(allUnread)) { emissions ->
                assertEquals(listOf(10L), emissions.receive().map { it.itemId })
                s.entries.setRead(10, read = true, at = 500)
                assertEquals(emptyList(), emissions.receive())
            }
        },
        Case("folders and feeds emit again when they change") { s ->
            s.subscriptions()
            observing(s.entries.folders()) { emissions ->
                assertEquals(listOf(comics), emissions.receive())
                s.entries.apply(SyncPlan(foldersToUpsert = listOf(comics.copy(name = "Webcomics"))))
                assertEquals(listOf(comics.copy(name = "Webcomics")), emissions.receive())
            }
            observing(s.entries.feeds()) { emissions ->
                assertEquals(3, emissions.receive().size)
                s.entries.apply(SyncPlan(feedIdsToDelete = setOf(feedC.id)))
                assertEquals(setOf(feedA, feedB), emissions.receive().toSet())
            }
        },
        Case("clearing removes folders, feeds, items and queued ops") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            s.local.clear()
            assertEquals(emptyList(), s.entries.folders().first())
            assertEquals(emptyList(), s.entries.feeds().first())
            assertEquals(emptySet(), s.entries.itemIds())
            assertEquals(emptyList(), s.pending.all())
        },
    )

    /** The scenarios of entry-filters, against the store's own query. */
    val filterCases: List<Case> = listOf(
        Case("the Unread filter lists every unread entry and no read entry (Unread filter)") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedB.id, unread = false), item(12, feedC.id, starred = true))
            assertEquals(listOf(12L, 10L), s.listedIds(EntryList(StateFilter.UNREAD)))
        },
        Case("the Read filter lists the read entries and no unread entry (Read filter)") { s ->
            s.subscriptions(
                item(10, feedA.id),
                item(11, feedB.id, unread = false),
                item(12, feedC.id, unread = false, starred = true),
            )
            assertEquals(listOf(12L, 11L), s.listedIds(EntryList(StateFilter.READ)))
        },
        Case("the Starred filter lists starred entries, read or unread (Starred filter)") { s ->
            s.subscriptions(
                item(10, feedA.id, starred = true),
                item(11, feedB.id, unread = false, starred = true),
                item(12, feedC.id),
            )
            assertEquals(listOf(11L, 10L), s.listedIds(EntryList(StateFilter.STARRED)))
        },
        Case("a folder lists the entries of its feeds and no others (Folder source)") { s ->
            s.subscriptions(
                item(10, feedA.id),
                item(20, feedB.id),
                item(30, feedC.id),
                item(21, feedB.id, unread = false),
            )
            assertEquals(listOf(20L, 10L), s.listedIds(EntryList(source = EntrySource.Folder(comics.id))))
            assertEquals(listOf(21L), s.listedIds(EntryList(StateFilter.READ, EntrySource.Folder(comics.id))))
            assertEquals(emptyList(), s.listedIds(EntryList(source = EntrySource.Folder(news.id))))
        },
        Case("a feed lists only its own entries (Feed source)") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id, starred = true), item(20, feedB.id, starred = true))
            assertEquals(listOf(11L, 10L), s.listedIds(EntryList(source = EntrySource.Feed(feedA.id))))
            assertEquals(listOf(11L), s.listedIds(EntryList(StateFilter.STARRED, EntrySource.Feed(feedA.id))))
            assertEquals(emptyList(), s.listedIds(EntryList(source = EntrySource.Feed(99))))
        },
        Case("every list is newest first, ties by id, whatever its filter (Starred list order)") { s ->
            val in2025 = 1_735_689_600L
            val in2026 = 1_767_225_600L
            s.subscriptions(
                item(10, feedA.id, pubDate = in2025, starred = true),
                item(11, feedC.id, pubDate = in2026, unread = false, starred = true),
                item(12, feedB.id, pubDate = in2025, unread = false, starred = true),
            )
            assertEquals(listOf(11L, 12L, 10L), s.listedIds(EntryList(StateFilter.STARRED)))
        },
        Case("the ids of a list are the ids of its entries, in the same order") { s ->
            s.subscriptions(
                item(10, feedA.id, pubDate = 100),
                item(11, feedB.id, pubDate = 300),
                item(12, feedC.id, pubDate = 100),
                item(13, feedA.id, pubDate = 200, unread = false, starred = true),
            )
            val lists = StateFilter.entries.flatMap { state ->
                listOf(EntrySource.All, EntrySource.Folder(comics.id), EntrySource.Feed(feedC.id)).map {
                    EntryList(state, it)
                }
            }
            lists.forEach { list -> assertEquals(s.listedIds(list), s.entries.entryIds(list), "$list") }
            assertEquals(listOf(11L, 12L, 10L), s.entries.entryIds(allUnread))
        },
        Case("a feed in a folder that is not stored is still listed under all feeds and its own source") { s ->
            val moved = feed(4, "Moved", folderId = 99)
            s.entries.apply(SyncPlan(listOf(moved), itemsToUpsert = listOf(item(40, moved.id))))
            assertEquals(listOf(40L), s.listedIds())
            assertEquals(listOf(40L), s.listedIds(EntryList(source = EntrySource.Feed(moved.id))))
            assertEquals(listOf(40L), s.listedIds(EntryList(source = EntrySource.Folder(99))))
        },
        Case("the unread counts are per feed, without feeds that have nothing unread (Unread counts per source)") { s ->
            s.subscriptions(
                item(10, feedA.id),
                item(11, feedA.id),
                item(12, feedA.id, starred = true),
                item(20, feedB.id, unread = false),
                item(30, feedC.id),
            )
            assertEquals(mapOf(feedA.id to 3, feedC.id to 1), s.entries.unreadCounts().first())
        },
        Case("the unread counts follow reads and unreads on the device (Count after reading)") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id), item(12, feedA.id))
            observing(s.entries.unreadCounts()) { emissions ->
                assertEquals(mapOf(feedA.id to 3), emissions.receive())
                s.entries.setRead(10, read = true, at = 500)
                assertEquals(mapOf(feedA.id to 2), emissions.receive())
                s.entries.setRead(10, read = false, at = 600)
                assertEquals(mapOf(feedA.id to 3), emissions.receive())
            }
        },
        Case(
            "a list follows its filter when an entry changes state (entry-list Returning from an entry marked unread)",
        ) { s ->
            s.subscriptions(item(10, feedA.id, unread = false), item(11, feedA.id, unread = false))
            val read = EntryList(StateFilter.READ)
            observing(s.entries.entries(read)) { emissions ->
                assertEquals(listOf(11L, 10L), emissions.receive().map { it.itemId })
                s.entries.setRead(10, read = false, at = 500)
                assertEquals(listOf(11L), emissions.receive().map { it.itemId })
            }
            assertEquals(listOf(10L), s.listedIds())
        },
        Case(
            "a starred entry joins the Starred list, an unstarred one leaves it (entry-view Star, Unstar an entry)",
        ) { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id, starred = true))
            val starred = EntryList(StateFilter.STARRED)
            s.entries.setStarred(10, starred = true, at = 500)
            assertEquals(listOf(11L, 10L), s.listedIds(starred))
            s.entries.setStarred(11, starred = false, at = 600)
            assertEquals(listOf(10L), s.listedIds(starred))
            assertEquals(
                listOf(EntrySummary(10, "Item 10", "Feed A", item(10, 1).pubDate, unread = true, starred = true)),
                s.listed(starred),
            )
        },
    )

    /** feed-sync "State change queue": the flag changes at once, and the latest value per (item, kind) is queued. */
    val queueCases: List<Case> = listOf(
        Case("reading an entry keeps it with its read flag and queues (READ, true)") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id))
            assertTrue(s.entries.setRead(10, read = true, at = 500))
            assertEquals(listOf(11L), s.listedIds())
            assertEquals(listOf(10L), s.listedIds(EntryList(StateFilter.READ)))
            assertEquals(false, s.stored(10)?.unread)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 500)), s.pending.all())
        },
        Case("marking an entry unread queues (READ, false)") { s ->
            s.subscriptions(item(10, feedA.id, unread = false))
            assertTrue(s.entries.setRead(10, read = false, at = 500))
            assertEquals(true, s.stored(10)?.unread)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 500)), s.pending.all())
        },
        Case("starring and unstarring queue (STARRED, true) and (STARRED, false)") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id, starred = true))
            assertTrue(s.entries.setStarred(10, starred = true, at = 500))
            assertTrue(s.entries.setStarred(11, starred = false, at = 600))
            assertEquals(true, s.stored(10)?.starred)
            assertEquals(false, s.stored(11)?.starred)
            assertEquals(
                listOf(
                    PendingOp(10, PendingOp.Kind.STARRED, value = true, createdAt = 500),
                    PendingOp(11, PendingOp.Kind.STARRED, value = false, createdAt = 600),
                ),
                s.pending.all(),
            )
        },
        Case(
            "read, then marked unread, is one op holding the later value (Read, then marked unread before delivery)",
        ) { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            s.entries.setRead(10, read = false, at = 600)
            assertEquals(true, s.stored(10)?.unread)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 600)), s.pending.all())
        },
        Case("read and starred are two ops, both kept (Read and starred)") { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            s.entries.setStarred(10, starred = true, at = 600)
            assertEquals(
                listOf(
                    PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 500),
                    PendingOp(10, PendingOp.Kind.STARRED, value = true, createdAt = 600),
                ),
                s.pending.all(),
            )
        },
        Case("setting the value an entry already has changes nothing and queues nothing") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id, unread = false, starred = true))
            assertFalse(s.entries.setRead(10, read = false, at = 500))
            assertFalse(s.entries.setRead(11, read = true, at = 500))
            assertFalse(s.entries.setStarred(10, starred = false, at = 500))
            assertFalse(s.entries.setStarred(11, starred = true, at = 500))
            assertEquals(emptyList(), s.pending.all())
        },
        Case("an entry that is not stored is not changed and nothing is queued") { s ->
            assertFalse(s.entries.setRead(10, read = true, at = 500))
            assertFalse(s.entries.setStarred(10, starred = true, at = 500))
            assertEquals(emptyList(), s.pending.all())
        },
        Case("pending ops come oldest first, and removing them keeps ops queued later") { s ->
            s.subscriptions(item(10, feedA.id), item(11, feedA.id), item(12, feedA.id))
            s.entries.setRead(11, read = true, at = 700)
            s.entries.setRead(10, read = true, at = 600)
            s.entries.setStarred(12, starred = true, at = 800)
            val delivered = s.pending.all()
            assertEquals(listOf(10L, 11L, 12L), delivered.map { it.itemId })

            s.entries.setRead(10, read = false, at = 900)
            s.pending.remove(delivered)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 900)), s.pending.all())
        },
        Case("an op is only removed with its exact value and time (Change made while a delivery is under way)") { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            val sent = s.pending.all()
            s.entries.setRead(10, read = false, at = 500)
            s.pending.remove(sent)
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 500)), s.pending.all())
        },
        Case("removing ops that are not queued changes nothing") { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            s.pending.remove(listOf(PendingOp(10, PendingOp.Kind.STARRED, value = true, createdAt = 500)))
            s.pending.remove(emptyList())
            assertEquals(1, s.pending.all().size)
        },
        Case("a sync that deletes an item keeps its queued ops for delivery") { s ->
            s.subscriptions(item(10, feedA.id))
            s.entries.setRead(10, read = true, at = 500)
            s.entries.apply(SyncPlan(itemIdsToDelete = setOf(10)))
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 500)), s.pending.all())
        },
    )

    val cases: List<Case> = storeCases + filterCases + queueCases
}
