package de.drehtuer.nextrss.data

import androidx.room.withTransaction
import de.drehtuer.nextrss.domain.account.LocalData
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.EntryStore
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.entry.SyncPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The local stores on Room. It only persists; every decision is made in :domain (design.md §1). */
class RoomLocalStore(private val database: NextRssDatabase) : EntryStore, PendingOpStore, LocalData {
    private val dao = database.entries()

    override fun unreadEntries(): Flow<List<EntrySummary>> = dao.unreadEntries().map { rows ->
        rows.map { EntrySummary(it.itemId, it.title, it.feedTitle, it.pubDate) }
    }

    override suspend fun entry(itemId: Long): Entry? = dao.entry(itemId)?.let { Entry(it.item.toItem(), it.feedTitle) }

    override suspend fun feedIds(): Set<Long> = dao.feedIds().toSet()

    override suspend fun itemIds(): Set<Long> = dao.itemIds().toSet()

    override suspend fun apply(plan: SyncPlan) = database.withTransaction {
        plan.feedIdsToDelete.chunkedForSql().forEach { dao.deleteFeeds(it) }
        plan.itemIdsToDelete.chunkedForSql().forEach { dao.deleteItems(it) }
        dao.upsertFeeds(plan.feedsToUpsert.map { it.toEntity() })
        dao.upsertItems(plan.itemsToUpsert.map { it.toEntity() })
    }

    override suspend fun markRead(itemId: Long, at: Long): Boolean = database.withTransaction {
        val removed = dao.deleteUnreadItem(itemId) > 0
        if (removed) dao.upsertOp(PendingOpEntity(itemId, PendingOp.Op.READ.name, at))
        removed
    }

    override suspend fun all(): List<PendingOp> =
        dao.pendingOps().map { PendingOp(it.itemId, PendingOp.Op.valueOf(it.op), it.createdAt) }

    override suspend fun pendingItemIds(): Set<Long> = dao.pendingItemIds().toSet()

    override suspend fun remove(ops: Collection<PendingOp>) = database.withTransaction {
        ops.forEach { dao.deleteOp(it.itemId, it.op.name, it.createdAt) }
    }

    override suspend fun clear() = database.withTransaction {
        // Deleting the feeds deletes their items through the foreign key.
        dao.deleteAllFeeds()
        dao.deleteAllOps()
    }
}

/** SQLite limits the number of parameters of one statement; 500 stays well below every limit. */
private fun Collection<Long>.chunkedForSql(): List<List<Long>> = chunked(500)

private fun Feed.toEntity() = FeedEntity(id, title, url, faviconLink, folderId)

private fun Item.toEntity() =
    ItemEntity(id, feedId, title, author, url, pubDate, body, enclosureMime, enclosureLink, starred)

private fun ItemEntity.toItem() = Item(id, feedId, title, author, url, pubDate, body, enclosureMime, enclosureLink, starred)
