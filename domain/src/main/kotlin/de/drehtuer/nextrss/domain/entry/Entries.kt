package de.drehtuer.nextrss.domain.entry

import kotlinx.coroutines.flow.Flow

/** A Nextcloud News folder. Folders are managed in Nextcloud, never in the app. */
data class Folder(val id: Long, val name: String)

/**
 * A subscribed feed, as Nextcloud News reports it. Feeds are managed in Nextcloud, never in the app. [folderId] is null
 * for a feed without a folder.
 */
data class Feed(val id: Long, val title: String, val url: String, val faviconLink: String?, val folderId: Long?)

/**
 * An item of a feed with its read and starred state. [pubDate] is in seconds since the epoch; [title] is plain text,
 * null if there is none.
 */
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
    val unread: Boolean,
    val starred: Boolean,
)

/** A row of the entry list and the widget; [unread] and [starred] style it (entry-list "Read and starred rows"). */
data class EntrySummary(
    val itemId: Long,
    val title: String?,
    val feedTitle: String,
    val pubDate: Long,
    val unread: Boolean,
    val starred: Boolean,
)

/** An entry with everything the entry view shows. */
data class Entry(val item: Item, val feedTitle: String)

/**
 * A change of an item's state on the device that the server has not confirmed yet: the latest [value] of one [kind] of
 * state. [value] is true for read or starred, false for unread or unstarred. [createdAt] (seconds since the epoch)
 * tells two ops with the same item and kind apart, so delivery removes exactly the op it sent (design.md §3).
 */
data class PendingOp(val itemId: Long, val kind: Kind, val value: Boolean, val createdAt: Long) {
    enum class Kind { READ, STARRED }
}

/** The local copy of folders, feeds and items. Every [Flow] emits the current value first, then after every change. */
interface EntryStore {
    /** The entries of [list] in [ENTRY_ORDER]: those whose item and feed [EntryList.matches]. */
    fun entries(list: EntryList): Flow<List<EntrySummary>>

    /** The ids of [entries] of [list], in the same order, read once. */
    suspend fun entryIds(list: EntryList): List<Long>

    /** The entry with this id, or null while it is not stored. */
    fun entry(itemId: Long): Flow<Entry?>

    /** All folders, in no particular order. */
    fun folders(): Flow<List<Folder>>

    /** All feeds, in no particular order. */
    fun feeds(): Flow<List<Feed>>

    /** The number of unread items per feed id; feeds without unread items are left out. */
    fun unreadCounts(): Flow<Map<Long, Int>>

    suspend fun itemIds(): Set<Long>

    /** Applies the result of a sync in one transaction. */
    suspend fun apply(plan: SyncPlan)

    /**
     * Sets the item's read flag and queues `(READ, read)` for it, replacing the READ op queued for the item before, in
     * one transaction. Returns false, and changes nothing, if the item is not stored or its flag already is [read].
     */
    suspend fun setRead(itemId: Long, read: Boolean, at: Long): Boolean

    /** Like [setRead], for the starred flag and the STARRED op. */
    suspend fun setStarred(itemId: Long, starred: Boolean, at: Long): Boolean
}

/** The state changes waiting for delivery to the server: at most one op per item and [PendingOp.Kind]. */
interface PendingOpStore {
    /** All queued ops, oldest first. */
    suspend fun all(): List<PendingOp>

    /** Removes exactly these ops, equal in all four fields; an op queued for the same item and kind later stays. */
    suspend fun remove(ops: Collection<PendingOp>)
}

/** What a sync changes in the [EntryStore]. */
data class SyncPlan(
    val feedsToUpsert: List<Feed> = emptyList(),
    val feedIdsToDelete: Set<Long> = emptySet(),
    val itemsToUpsert: List<Item> = emptyList(),
    val itemIdsToDelete: Set<Long> = emptySet(),
    val foldersToUpsert: List<Folder> = emptyList(),
    val folderIdsToDelete: Set<Long> = emptySet(),
)
