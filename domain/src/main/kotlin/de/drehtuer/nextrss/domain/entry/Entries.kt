package de.drehtuer.nextrss.domain.entry

import kotlinx.coroutines.flow.Flow

/** A subscribed feed, as Nextcloud News reports it. Feeds are managed in Nextcloud, never in the app. */
data class Feed(val id: Long, val title: String, val url: String, val faviconLink: String?, val folderId: Long?)

/** An unread item of a feed. [pubDate] is in seconds since the epoch; [title] is plain text, null if there is none. */
data class Item(
    val id: Long,
    val feedId: Long,
    val title: String?,
    val author: String?,
    val url: String?,
    val pubDate: Long,
    val body: String?,
    val enclosureMime: String?,
    val enclosureLink: String?,
    val starred: Boolean,
)

/** A row of the entry list and the widget. */
data class EntrySummary(val itemId: Long, val title: String?, val feedTitle: String, val pubDate: Long)

/** An entry with everything the entry view shows. */
data class Entry(val item: Item, val feedTitle: String)

/** A change of an item's state on the device that the server has not confirmed yet. */
data class PendingOp(val itemId: Long, val op: Op, val createdAt: Long) {
    enum class Op { READ }
}

/** The local copy of feeds and unread items. */
interface EntryStore {
    /** The unread entries of all feeds in [ENTRY_ORDER], updated whenever they change. */
    fun unreadEntries(): Flow<List<EntrySummary>>

    suspend fun entry(itemId: Long): Entry?

    suspend fun feedIds(): Set<Long>

    suspend fun itemIds(): Set<Long>

    /** Applies the result of a sync in one transaction. */
    suspend fun apply(plan: SyncPlan)

    /**
     * Removes the item from the unread entries and queues a READ op for it, replacing any op queued for the item before,
     * in one transaction. Returns false if there was no such unread item.
     */
    suspend fun markRead(itemId: Long, at: Long): Boolean
}

/** The read-marks and other state changes waiting for delivery to the server. */
interface PendingOpStore {
    /** All queued ops, oldest first. */
    suspend fun all(): List<PendingOp>

    /** The items that have an op queued. */
    suspend fun pendingItemIds(): Set<Long>

    /** Removes exactly these ops; an op queued for the same item later stays. */
    suspend fun remove(ops: Collection<PendingOp>)
}

/** What a sync changes in the [EntryStore]. */
data class SyncPlan(
    val feedsToUpsert: List<Feed> = emptyList(),
    val feedIdsToDelete: Set<Long> = emptySet(),
    val itemsToUpsert: List<Item> = emptyList(),
    val itemIdsToDelete: Set<Long> = emptySet(),
)
