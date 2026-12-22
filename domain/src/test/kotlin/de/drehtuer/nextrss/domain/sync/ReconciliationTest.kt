package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/** feed-sync "Entry sync" and "Feed and folder sync": what a sync changes on the device. */
class ReconciliationTest {
    private val comics = folder(5, "Comics")
    private val feedA = feed(1, "A", folderId = comics.id)
    private val feedB = feed(2, "B")

    private fun server(
        unread: List<Item> = emptyList(),
        recent: List<Item> = emptyList(),
        starred: List<Item> = emptyList(),
    ) = ServerSnapshot(listOf(comics), listOf(feedA), unread, recent, starred)

    private fun local(itemIds: Set<Long> = emptySet(), pending: List<PendingOp> = emptyList()) =
        LocalSnapshot(folderIds = setOf(comics.id), feedIds = setOf(feedA.id), itemIds = itemIds, pendingOps = pending)

    private fun read(itemId: Long, value: Boolean = true) = PendingOp(itemId, PendingOp.Kind.READ, value, createdAt = 1)

    private fun star(itemId: Long, value: Boolean = true) =
        PendingOp(itemId, PendingOp.Kind.STARRED, value, createdAt = 1)

    @Nested
    inner class EntrySync {
        @Test
        fun `a new entry on the server is added (New entry on server)`() {
            assertEquals(
                SyncPlan(
                    feedsToUpsert = listOf(feedA),
                    itemsToUpsert = listOf(item(10, 1)),
                    foldersToUpsert = listOf(comics),
                ),
                reconcile(server(unread = listOf(item(10, 1)), recent = listOf(item(10, 1))), local()),
            )
        }

        @Test
        fun `an entry that changed on the server is updated`() {
            val changed = item(10, 1, title = "Corrected title")
            assertEquals(listOf(changed), reconcile(server(unread = listOf(changed)), local(setOf(10))).itemsToUpsert)
        }

        @Test
        fun `the unread, recent and starred items are merged by id`() {
            val unread = item(10, 1)
            val readRecent = item(11, 1, unread = false)
            val starredOld = item(3, 1, unread = false, starred = true)
            val plan = reconcile(
                server(
                    unread = listOf(unread),
                    recent = listOf(readRecent, unread),
                    starred = listOf(starredOld, unread),
                ),
                local(),
            )
            assertEquals(listOf(unread, readRecent, starredOld), plan.itemsToUpsert)
        }

        @Test
        fun `an entry read elsewhere is kept as read while among the newest (Entry read on another device)`() {
            val plan = reconcile(server(recent = listOf(item(10, 1, unread = false))), local(setOf(10)))
            assertEquals(listOf(item(10, 1, unread = false)), plan.itemsToUpsert)
            assertEquals(emptySet<Nothing>(), plan.itemIdsToDelete)
        }

        @Test
        fun `an entry starred on another device is stored as starred (Entry starred on another device)`() {
            val starred = item(10, 1, starred = true)
            val plan = reconcile(server(unread = listOf(starred), starred = listOf(starred)), local(setOf(10)))
            assertEquals(listOf(starred), plan.itemsToUpsert)
        }

        @Test
        fun `a read, unstarred entry that is no longer among the newest is removed (Old read entry)`() {
            val plan = reconcile(server(recent = listOf(item(11, 1, unread = false))), local(setOf(10, 11)))
            assertEquals(setOf(10L), plan.itemIdsToDelete)
        }

        @Test
        fun `a starred, read entry older than the newest stays (Old starred entry)`() {
            val old = item(3, 1, unread = false, starred = true)
            val plan = reconcile(server(starred = listOf(old)), local(setOf(3)))
            assertEquals(listOf(old), plan.itemsToUpsert)
            assertEquals(emptySet<Nothing>(), plan.itemIdsToDelete)
        }

        @Test
        fun `an entry the server purged is removed`() {
            assertEquals(setOf(10L), reconcile(server(), local(setOf(10))).itemIdsToDelete)
        }

        @Test
        fun `item titles are stored as plain text`() {
            val plan =
                reconcile(
                    server(unread = listOf(item(10, 1, title = "Tom &amp; <b>Jerry</b>"), item(11, 1, title = " "))),
                    local(),
                )
            assertEquals(listOf("Tom & Jerry", null), plan.itemsToUpsert.map { it.title })
        }

        @Test
        fun `an item of a feed the server did not list is not stored`() {
            assertEquals(emptyList<Nothing>(), reconcile(server(unread = listOf(item(20, 2))), local()).itemsToUpsert)
        }
    }

    @Nested
    inner class PendingChanges {
        @Test
        fun `an entry read on the device but not yet confirmed is stored read, with the server's other fields`() {
            val plan =
                reconcile(server(unread = listOf(item(10, 1, title = "New title"))), local(setOf(10), listOf(read(10))))
            assertEquals(listOf(item(10, 1, title = "New title", unread = false)), plan.itemsToUpsert)
        }

        @Test
        fun `an entry marked unread on the device but not yet confirmed stays unread`() {
            val plan =
                reconcile(
                    server(recent = listOf(item(10, 1, unread = false))),
                    local(setOf(10), listOf(read(10, value = false))),
                )
            assertEquals(listOf(item(10, 1, unread = true)), plan.itemsToUpsert)
        }

        @Test
        fun `a star not yet confirmed stays, and so does an unstar (Entry starred offline)`() {
            val plan = reconcile(
                server(
                    unread = listOf(item(10, 1), item(11, 1, starred = true)),
                    starred = listOf(item(11, 1, starred = true)),
                ),
                local(setOf(10, 11), listOf(star(10), star(11, value = false))),
            )
            assertEquals(listOf(item(10, 1, starred = true), item(11, 1, starred = false)), plan.itemsToUpsert)
        }

        @Test
        fun `a pending op overrides only its own kind`() {
            val plan = reconcile(
                server(recent = listOf(item(10, 1, unread = false, starred = true))),
                local(setOf(10), listOf(read(10, value = false))),
            )
            assertEquals(listOf(item(10, 1, unread = true, starred = true)), plan.itemsToUpsert)
        }

        @Test
        fun `both pending kinds of one item apply (Read and starred)`() {
            val plan = reconcile(server(unread = listOf(item(10, 1))), local(setOf(10), listOf(read(10), star(10))))
            assertEquals(listOf(item(10, 1, unread = false, starred = true)), plan.itemsToUpsert)
        }

        @Test
        fun `an item with a pending op is never deleted, even outside the window`() {
            val plan = reconcile(server(), local(setOf(10, 11, 12), listOf(read(10), star(11, value = false))))
            assertEquals(emptyList<Nothing>(), plan.itemsToUpsert)
            assertEquals(setOf(12L), plan.itemIdsToDelete)
        }
    }

    @Nested
    inner class FeedAndFolderSync {
        @Test
        fun `a renamed feed is updated (Feed renamed in Nextcloud)`() {
            val renamed = feedA.copy(title = "A, renamed")
            val plan = reconcile(server().copy(feeds = listOf(renamed)), local())
            assertEquals(listOf(renamed), plan.feedsToUpsert)
            assertEquals(emptySet<Nothing>(), plan.feedIdsToDelete)
        }

        @Test
        fun `an unsubscribed feed is removed with its entries (Feed unsubscribed in Nextcloud)`() {
            val plan = reconcile(
                ServerSnapshot(
                    listOf(comics),
                    listOf(feedB),
                    unreadItems = listOf(item(20, 2)),
                    recentItems = emptyList(),
                    starredItems = emptyList(),
                ),
                LocalSnapshot(setOf(comics.id), setOf(1, 2), setOf(10, 20), emptyList()),
            )
            assertEquals(setOf(1L), plan.feedIdsToDelete)
            assertEquals(setOf(10L), plan.itemIdsToDelete)
        }

        @Test
        fun `a feed moved to another folder is stored with its new folder (Feed moved to another folder)`() {
            val news = folder(6, "News")
            val moved = feedA.copy(folderId = news.id)
            val plan = reconcile(server().copy(folders = listOf(comics, news), feeds = listOf(moved)), local())
            assertEquals(listOf(moved), plan.feedsToUpsert)
            assertEquals(listOf(comics, news), plan.foldersToUpsert)
        }

        @Test
        fun `a renamed folder is updated (Folder renamed in Nextcloud)`() {
            val renamed = comics.copy(name = "Webcomics")
            assertEquals(listOf(renamed), reconcile(server().copy(folders = listOf(renamed)), local()).foldersToUpsert)
        }

        @Test
        fun `a folder removed in Nextcloud is removed`() {
            val plan = reconcile(server().copy(folders = emptyList()), local())
            assertEquals(emptyList<Nothing>(), plan.foldersToUpsert)
            assertEquals(setOf(comics.id), plan.folderIdsToDelete)
        }
    }

    @Test
    fun `nothing to change gives a plan without deletions`() {
        val plan = reconcile(server(unread = listOf(item(10, 1))), local(setOf(10)))
        assertEquals(
            SyncPlan(
                feedsToUpsert = listOf(feedA),
                itemsToUpsert = listOf(item(10, 1)),
                foldersToUpsert = listOf(comics),
            ),
            plan,
        )
    }
}
