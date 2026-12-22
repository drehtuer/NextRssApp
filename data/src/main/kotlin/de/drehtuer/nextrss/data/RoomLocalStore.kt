package de.drehtuer.nextrss.data

import androidx.room.withTransaction
import de.drehtuer.nextrss.domain.account.LocalData
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntryStore
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The local stores on Room. It only persists; every decision is made in :domain (design.md §1), and
 * `EntryStoreContract` checks that it behaves like the in-memory fake. Every [Flow] emits only when its value changed.
 * The [EntryStore] part is [RoomEntryStore].
 */
class RoomLocalStore(private val database: NextRssDatabase) :
    EntryStore by RoomEntryStore(database),
    PendingOpStore,
    LocalData {
    private val queue = database.pendingOps()

    override suspend fun all(): List<PendingOp> =
        queue.all().map { PendingOp(it.itemId, PendingOp.Kind.valueOf(it.kind), it.value, it.createdAt) }

    override suspend fun remove(ops: Collection<PendingOp>) = database.withTransaction {
        ops.forEach { queue.delete(it.itemId, it.kind.name, it.value, it.createdAt) }
    }

    override suspend fun clear() = database.withTransaction {
        // Deleting the feeds deletes their items through the foreign key.
        database.sources().deleteAllFolders()
        database.sources().deleteAllFeeds()
        queue.deleteAll()
    }
}

/** Folders, feeds and items, and the state changes that also queue an op. */
internal class RoomEntryStore(private val database: NextRssDatabase) : EntryStore {
    private val items = database.entries()
    private val sources = database.sources()

    override fun entries(list: EntryList): Flow<List<EntrySummary>> = with(ListQuery(list)) {
        items.entries(unread, starred, folderId, feedId)
    }.map { rows ->
        rows.map { EntrySummary(it.itemId, it.title, it.feedTitle, it.pubDate, it.unread, it.starred) }
    }.distinctUntilChanged()

    override suspend fun entryIds(list: EntryList): List<Long> = with(ListQuery(list)) {
        items.entryIds(unread, starred, folderId, feedId)
    }

    override fun entry(itemId: Long): Flow<Entry?> = items.entry(itemId)
        .map { row -> row?.let { Entry(it.item.toItem(), it.feedTitle) } }
        .distinctUntilChanged()

    override fun folders(): Flow<List<Folder>> =
        sources.folders().map { rows -> rows.map { Folder(it.id, it.name) } }.distinctUntilChanged()

    override fun feeds(): Flow<List<Feed>> =
        sources.feeds().map { rows -> rows.map { it.toFeed() } }.distinctUntilChanged()

    override fun unreadCounts(): Flow<Map<Long, Int>> =
        items.unreadCounts().map { rows -> rows.associate { it.feedId to it.count } }.distinctUntilChanged()

    override suspend fun itemIds(): Set<Long> = items.itemIds().toSet()

    override suspend fun apply(plan: SyncPlan) = database.withTransaction {
        plan.folderIdsToDelete.chunkedForSql().forEach { sources.deleteFolders(it) }
        // Deleting a feed deletes its items through the foreign key; queued ops have none and stay.
        plan.feedIdsToDelete.chunkedForSql().forEach { sources.deleteFeeds(it) }
        plan.itemIdsToDelete.chunkedForSql().forEach { items.deleteItems(it) }
        sources.upsertFolders(plan.foldersToUpsert.map { FolderEntity(it.id, it.name) })
        // Feeds before items, so an item's feed always exists.
        sources.upsertFeeds(plan.feedsToUpsert.map { it.toEntity() })
        items.upsertItems(plan.itemsToUpsert.map { it.toEntity() })
    }

    override suspend fun setRead(itemId: Long, read: Boolean, at: Long): Boolean =
        database.changeAndQueue(PendingOpEntity(itemId, PendingOp.Kind.READ.name, read, at)) {
            items.setUnread(itemId, unread = !read)
        }

    override suspend fun setStarred(itemId: Long, starred: Boolean, at: Long): Boolean =
        database.changeAndQueue(PendingOpEntity(itemId, PendingOp.Kind.STARRED.name, starred, at)) {
            items.setStarred(itemId, starred)
        }
}

/**
 * Runs [update] and, if it changed a row, queues [op] in place of the op of the same item and kind, in one transaction.
 */
private suspend fun NextRssDatabase.changeAndQueue(op: PendingOpEntity, update: suspend () -> Int): Boolean =
    withTransaction {
        val changed = update() > 0
        if (changed) pendingOps().upsert(op)
        changed
    }

/**
 * The parameters of the list query for [list]: the allowed values of `unread` and `starred` for its state filter, and
 * the folder or feed of its source. The same rules as `EntryList.matches`.
 */
private class ListQuery(list: EntryList) {
    val unread: List<Boolean> = when (list.state) {
        StateFilter.UNREAD -> listOf(true)
        StateFilter.READ -> listOf(false)
        StateFilter.STARRED -> BOTH
    }
    val starred: List<Boolean> = if (list.state == StateFilter.STARRED) listOf(true) else BOTH
    val folderId: Long? = (list.source as? EntrySource.Folder)?.folderId
    val feedId: Long? = (list.source as? EntrySource.Feed)?.feedId
}

/** Both values of a flag, for a state filter that does not restrict it. */
private val BOTH = listOf(false, true)

/** SQLite limits the number of parameters of one statement; this stays well below every limit. */
private const val SQL_CHUNK_SIZE = 500

private fun Collection<Long>.chunkedForSql(): List<List<Long>> = chunked(SQL_CHUNK_SIZE)

private fun Feed.toEntity() = FeedEntity(id, title, url, faviconLink, folderId)

private fun FeedEntity.toFeed() = Feed(id, title, url, faviconLink, folderId)

private fun Item.toEntity() = ItemEntity(
    id = id,
    feedId = feedId,
    title = title,
    author = author,
    url = url,
    pubDate = pubDate,
    body = body,
    enclosureMime = enclosureMime,
    enclosureLink = enclosureLink,
    starred = starred,
    unread = unread,
)

private fun ItemEntity.toItem() = Item(
    id = id,
    feedId = feedId,
    title = title,
    author = author,
    url = url,
    pubDate = pubDate,
    body = body,
    enclosureMime = enclosureMime,
    enclosureLink = enclosureLink,
    unread = unread,
    starred = starred,
)
