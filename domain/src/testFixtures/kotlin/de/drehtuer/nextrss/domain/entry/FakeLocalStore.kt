package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.LocalData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** An [EntryStore], [PendingOpStore] and [LocalData] in memory, behaving like the Room implementation. */
class FakeLocalStore : EntryStore, PendingOpStore, LocalData {
    private data class Contents(
        val feeds: Map<Long, Feed> = emptyMap(),
        val items: Map<Long, Item> = emptyMap(),
        val ops: Map<Long, PendingOp> = emptyMap(),
    )

    private val contents = MutableStateFlow(Contents())

    override fun unreadEntries(): Flow<List<EntrySummary>> = contents.map { c ->
        c.items.values.mapNotNull { item ->
            c.feeds[item.feedId]?.let { EntrySummary(item.id, item.title, it.title, item.pubDate) }
        }.sortedWith(ENTRY_ORDER)
    }

    override suspend fun entry(itemId: Long): Entry? {
        val c = contents.value
        val item = c.items[itemId] ?: return null
        val feed = c.feeds[item.feedId] ?: return null
        return Entry(item, feed.title)
    }

    override suspend fun feedIds(): Set<Long> = contents.value.feeds.keys

    override suspend fun itemIds(): Set<Long> = contents.value.items.keys

    override suspend fun apply(plan: SyncPlan) {
        contents.value = contents.value.let { c ->
            val feeds = (c.feeds - plan.feedIdsToDelete) + plan.feedsToUpsert.associateBy { it.id }
            // Like the foreign key in Room: an item needs its feed.
            require(plan.itemsToUpsert.all { it.feedId in feeds }) { "item of a feed that is not stored" }
            val items = (c.items - plan.itemIdsToDelete + plan.itemsToUpsert.associateBy { it.id })
                .filterValues { it.feedId in feeds }
            c.copy(feeds = feeds, items = items)
        }
    }

    override suspend fun markRead(itemId: Long, at: Long): Boolean {
        val c = contents.value
        if (itemId !in c.items) return false
        contents.value = c.copy(items = c.items - itemId, ops = c.ops + (itemId to PendingOp(itemId, PendingOp.Op.READ, at)))
        return true
    }

    override suspend fun all(): List<PendingOp> = contents.value.ops.values.sortedBy { it.createdAt }

    override suspend fun pendingItemIds(): Set<Long> = contents.value.ops.keys

    override suspend fun remove(ops: Collection<PendingOp>) {
        contents.value = contents.value.let { c -> c.copy(ops = c.ops.filterValues { it !in ops }) }
    }

    override suspend fun clear() {
        contents.value = Contents()
    }
}
