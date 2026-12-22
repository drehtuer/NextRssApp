package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.account.LocalData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * An [EntryStore], [PendingOpStore] and [LocalData] in memory, behaving like the Room implementation: both pass
 * [EntryStoreContract]. Lists are filtered with [EntryList.matches], the rule the Room query is checked against.
 */
class FakeLocalStore :
    EntryStore,
    PendingOpStore,
    LocalData {
    private data class Contents(
        val folders: Map<Long, Folder> = emptyMap(),
        val feeds: Map<Long, Feed> = emptyMap(),
        val items: Map<Long, Item> = emptyMap(),
        val ops: Map<Pair<Long, PendingOp.Kind>, PendingOp> = emptyMap(),
    )

    private val contents = MutableStateFlow(Contents())

    override fun entries(list: EntryList): Flow<List<EntrySummary>> = contents.map { c ->
        c.items.values.mapNotNull { item ->
            c.feeds[item.feedId]?.takeIf { list.matches(item, it) }?.let { feed ->
                EntrySummary(item.id, item.title, feed.title, item.pubDate, item.unread, item.starred)
            }
        }.sortedWith(ENTRY_ORDER)
    }.distinctUntilChanged()

    override suspend fun entryIds(list: EntryList): List<Long> = entries(list).first().map { it.itemId }

    override fun entry(itemId: Long): Flow<Entry?> = contents.map { c ->
        c.items[itemId]?.let { item -> c.feeds[item.feedId]?.let { Entry(item, it.title) } }
    }.distinctUntilChanged()

    override fun folders(): Flow<List<Folder>> = contents.map { it.folders.values.toList() }.distinctUntilChanged()

    override fun feeds(): Flow<List<Feed>> = contents.map { it.feeds.values.toList() }.distinctUntilChanged()

    override fun unreadCounts(): Flow<Map<Long, Int>> = contents.map { c ->
        c.items.values.filter { it.unread }.groupingBy { it.feedId }.eachCount()
    }.distinctUntilChanged()

    override suspend fun itemIds(): Set<Long> = contents.value.items.keys

    override suspend fun apply(plan: SyncPlan) {
        contents.value = contents.value.let { c ->
            val folders = c.folders - plan.folderIdsToDelete + plan.foldersToUpsert.associateBy { it.id }
            val feeds = (c.feeds - plan.feedIdsToDelete) + plan.feedsToUpsert.associateBy { it.id }
            // Like the foreign key in Room: an item needs its feed.
            require(plan.itemsToUpsert.all { it.feedId in feeds }) { "item of a feed that is not stored" }
            val items = (c.items - plan.itemIdsToDelete + plan.itemsToUpsert.associateBy { it.id })
                .filterValues { it.feedId in feeds }
            c.copy(folders = folders, feeds = feeds, items = items)
        }
    }

    override suspend fun setRead(itemId: Long, read: Boolean, at: Long): Boolean =
        change(itemId, PendingOp.Kind.READ, read, at) { it.copy(unread = !read) }

    override suspend fun setStarred(itemId: Long, starred: Boolean, at: Long): Boolean =
        change(itemId, PendingOp.Kind.STARRED, starred, at) { it.copy(starred = starred) }

    private fun change(itemId: Long, kind: PendingOp.Kind, value: Boolean, at: Long, update: (Item) -> Item): Boolean {
        val c = contents.value
        val item = c.items[itemId] ?: return false
        val changed = update(item)
        if (changed == item) return false
        contents.value = c.copy(
            items = c.items + (itemId to changed),
            ops = c.ops + ((itemId to kind) to PendingOp(itemId, kind, value, at)),
        )
        return true
    }

    override suspend fun all(): List<PendingOp> = contents.value.ops.values.sortedBy { it.createdAt }

    override suspend fun remove(ops: Collection<PendingOp>) {
        contents.value = contents.value.let { c -> c.copy(ops = c.ops.filterValues { it !in ops }) }
    }

    override suspend fun clear() {
        contents.value = Contents()
    }
}
