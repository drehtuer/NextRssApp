package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class ReconciliationTest {
    private val feedA = feed(1, "A")
    private val feedB = feed(2, "B")

    private fun plan(
        serverFeeds: List<de.drehtuer.nextrss.domain.entry.Feed> = listOf(feedA),
        serverItems: List<de.drehtuer.nextrss.domain.entry.Item> = emptyList(),
        localFeedIds: Set<Long> = emptySet(),
        localItemIds: Set<Long> = emptySet(),
        pendingItemIds: Set<Long> = emptySet(),
    ) = reconcile(serverFeeds, serverItems, localFeedIds, localItemIds, pendingItemIds)

    @Test
    fun `a new entry on the server is added (feed-sync New entry on server)`() {
        assertEquals(
            SyncPlan(feedsToUpsert = listOf(feedA), itemsToUpsert = listOf(item(10, 1))),
            plan(serverItems = listOf(item(10, 1)), localFeedIds = setOf(1)),
        )
    }

    @Test
    fun `an entry that changed on the server is updated`() {
        val changed = item(10, 1, title = "Corrected title")
        assertEquals(listOf(changed), plan(serverItems = listOf(changed), localItemIds = setOf(10)).itemsToUpsert)
    }

    @Test
    fun `an entry read on another device is removed (feed-sync Entry read on another device)`() {
        val plan = plan(serverItems = listOf(item(11, 1)), localItemIds = setOf(10, 11))
        assertEquals(setOf(10L), plan.itemIdsToDelete)
    }

    @Test
    fun `an entry the server purged is removed`() {
        assertEquals(setOf(10L), plan(serverItems = emptyList(), localItemIds = setOf(10)).itemIdsToDelete)
    }

    @Test
    fun `an entry read on the device but not yet confirmed is not added back`() {
        val plan = plan(serverItems = listOf(item(10, 1), item(11, 1)), pendingItemIds = setOf(10))
        assertEquals(listOf(item(11, 1)), plan.itemsToUpsert)
        assertEquals(emptySet(), plan.itemIdsToDelete)
    }

    @Test
    fun `a renamed feed is updated (feed-sync Feed renamed in Nextcloud)`() {
        val renamed = feedA.copy(title = "A, renamed")
        assertEquals(listOf(renamed), plan(serverFeeds = listOf(renamed), localFeedIds = setOf(1)).feedsToUpsert)
    }

    @Test
    fun `an unsubscribed feed is removed with its entries (feed-sync Feed unsubscribed in Nextcloud)`() {
        val plan = plan(
            serverFeeds = listOf(feedB),
            serverItems = listOf(item(20, 2)),
            localFeedIds = setOf(1, 2),
            localItemIds = setOf(10, 20),
        )
        assertEquals(setOf(1L), plan.feedIdsToDelete)
        assertEquals(setOf(10L), plan.itemIdsToDelete)
    }

    @Test
    fun `an item of a feed the server did not list is not stored`() {
        assertEquals(emptyList(), plan(serverFeeds = listOf(feedA), serverItems = listOf(item(20, 2))).itemsToUpsert)
    }

    @Test
    fun `item titles are stored as plain text`() {
        val stored = plan(serverItems = listOf(item(10, 1, title = "Tom &amp; <b>Jerry</b>"), item(11, 1, title = " "))).itemsToUpsert
        assertEquals(listOf("Tom & Jerry", null), stored.map { it.title })
    }

    @Test
    fun `nothing to change gives a plan without deletions`() {
        val plan = plan(serverItems = listOf(item(10, 1)), localFeedIds = setOf(1), localItemIds = setOf(10))
        assertEquals(SyncPlan(feedsToUpsert = listOf(feedA), itemsToUpsert = listOf(item(10, 1))), plan)
    }
}
