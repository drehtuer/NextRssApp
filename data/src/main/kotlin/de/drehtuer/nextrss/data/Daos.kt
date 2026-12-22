package de.drehtuer.nextrss.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The rows of one entry list, newest first, ties by id (ENTRY_ORDER in :domain). The state filter is given as the
 * allowed values of `unread` and `starred`, the source as an optional folder and an optional feed; [ListQuery] derives
 * them from an `EntryList`, and `EntryStoreContract` checks the result against `EntryList.matches`.
 */
private const val LIST_FROM_WHERE = """
    FROM items JOIN feeds ON feeds.id = items.feedId
    WHERE items.unread IN (:unread) AND items.starred IN (:starred)
      AND (:folderId IS NULL OR feeds.folderId = :folderId)
      AND (:feedId IS NULL OR items.feedId = :feedId)
    ORDER BY items.pubDate DESC, items.id DESC
"""

@Dao
interface EntryDao {
    @Query(
        "SELECT items.id AS itemId, items.title AS title, feeds.title AS feedTitle, items.pubDate AS pubDate, " +
            "items.unread AS unread, items.starred AS starred " + LIST_FROM_WHERE,
    )
    fun entries(
        unread: List<Boolean>,
        starred: List<Boolean>,
        folderId: Long?,
        feedId: Long?,
    ): Flow<List<EntrySummaryRow>>

    @Query("SELECT items.id " + LIST_FROM_WHERE)
    suspend fun entryIds(unread: List<Boolean>, starred: List<Boolean>, folderId: Long?, feedId: Long?): List<Long>

    @Query(
        "SELECT items.*, feeds.title AS feedTitle FROM items JOIN feeds ON feeds.id = items.feedId " +
            "WHERE items.id = :id",
    )
    fun entry(id: Long): Flow<EntryRow?>

    @Query("SELECT feedId, COUNT(*) AS count FROM items WHERE unread = 1 GROUP BY feedId")
    fun unreadCounts(): Flow<List<UnreadCountRow>>

    @Query("SELECT id FROM items")
    suspend fun itemIds(): List<Long>

    @Upsert
    suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<Long>)

    /** Returns the number of rows changed: 0 if the item is missing or already has this flag. */
    @Query("UPDATE items SET unread = :unread WHERE id = :id AND unread != :unread")
    suspend fun setUnread(id: Long, unread: Boolean): Int

    /** Like [setUnread], for the starred flag. */
    @Query("UPDATE items SET starred = :starred WHERE id = :id AND starred != :starred")
    suspend fun setStarred(id: Long, starred: Boolean): Int
}

/** Folders and feeds, the sources of the lists. */
@Dao
interface SourceDao {
    @Query("SELECT * FROM folders")
    fun folders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM feeds")
    fun feeds(): Flow<List<FeedEntity>>

    @Upsert
    suspend fun upsertFolders(folders: List<FolderEntity>)

    // Upsert, not replace: replacing a feed row would delete its items through the foreign key.
    @Upsert
    suspend fun upsertFeeds(feeds: List<FeedEntity>)

    @Query("DELETE FROM folders WHERE id IN (:ids)")
    suspend fun deleteFolders(ids: List<Long>)

    /** Their items go with them, through the foreign key. */
    @Query("DELETE FROM feeds WHERE id IN (:ids)")
    suspend fun deleteFeeds(ids: List<Long>)

    @Query("DELETE FROM folders")
    suspend fun deleteAllFolders()

    @Query("DELETE FROM feeds")
    suspend fun deleteAllFeeds()
}

/** The queue of state changes; one row per (item, kind). */
@Dao
interface PendingOpDao {
    @Upsert
    suspend fun upsert(op: PendingOpEntity)

    @Query("SELECT * FROM pending_ops ORDER BY createdAt, itemId, kind")
    suspend fun all(): List<PendingOpEntity>

    @Query(
        "DELETE FROM pending_ops " +
            "WHERE itemId = :itemId AND kind = :kind AND value = :value AND createdAt = :createdAt",
    )
    suspend fun delete(itemId: Long, kind: String, value: Boolean, createdAt: Long)

    @Query("DELETE FROM pending_ops")
    suspend fun deleteAll()
}
