package de.drehtuer.nextrss.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The local copy of feeds and unread items, and the queue of changes for the server (design.md §6). */
@Database(entities = [FeedEntity::class, ItemEntity::class, PendingOpEntity::class], version = 1, exportSchema = true)
abstract class NextRssDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    companion object {
        const val NAME = "nextrss.db"

        fun create(context: Context): NextRssDatabase =
            Room.databaseBuilder(context, NextRssDatabase::class.java, NAME).build()
    }
}

@Entity(tableName = "feeds")
data class FeedEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val url: String,
    val faviconLink: String?,
    val folderId: Long?,
)

/** [unread] is always true for now; the read filter of a later phase keeps read items too. */
@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(FeedEntity::class, ["id"], ["feedId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("feedId"), Index("pubDate", "id")],
)
data class ItemEntity(
    @PrimaryKey val id: Long,
    val feedId: Long,
    val title: String?,
    val author: String?,
    val url: String?,
    val pubDate: Long,
    val body: String?,
    val enclosureMime: String?,
    val enclosureLink: String?,
    val starred: Boolean,
    @ColumnInfo(defaultValue = "1") val unread: Boolean = true,
)

/** One queued op per item; a later op replaces an earlier one. */
@Entity(tableName = "pending_ops")
data class PendingOpEntity(@PrimaryKey val itemId: Long, val op: String, val createdAt: Long)

data class EntrySummaryRow(val itemId: Long, val title: String?, val feedTitle: String, val pubDate: Long)

data class EntryRow(@Embedded val item: ItemEntity, val feedTitle: String)

@Dao
interface EntryDao {
    // Same order as ENTRY_ORDER in :domain.
    @Query(
        """
        SELECT items.id AS itemId, items.title AS title, feeds.title AS feedTitle, items.pubDate AS pubDate
        FROM items JOIN feeds ON feeds.id = items.feedId
        WHERE items.unread = 1
        ORDER BY items.pubDate DESC, items.id DESC
        """,
    )
    fun unreadEntries(): Flow<List<EntrySummaryRow>>

    @Query("SELECT items.*, feeds.title AS feedTitle FROM items JOIN feeds ON feeds.id = items.feedId WHERE items.id = :itemId")
    suspend fun entry(itemId: Long): EntryRow?

    @Query("SELECT id FROM feeds")
    suspend fun feedIds(): List<Long>

    @Query("SELECT id FROM items")
    suspend fun itemIds(): List<Long>

    // Upsert, not replace: replacing a feed row would delete its items through the foreign key.
    @Upsert
    suspend fun upsertFeeds(feeds: List<FeedEntity>)

    @Upsert
    suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM feeds WHERE id IN (:ids)")
    suspend fun deleteFeeds(ids: List<Long>)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<Long>)

    @Query("DELETE FROM items WHERE id = :itemId AND unread = 1")
    suspend fun deleteUnreadItem(itemId: Long): Int

    @Upsert
    suspend fun upsertOp(op: PendingOpEntity)

    @Query("SELECT * FROM pending_ops ORDER BY createdAt, itemId")
    suspend fun pendingOps(): List<PendingOpEntity>

    @Query("SELECT itemId FROM pending_ops")
    suspend fun pendingItemIds(): List<Long>

    @Query("DELETE FROM pending_ops WHERE itemId = :itemId AND op = :op AND createdAt = :createdAt")
    suspend fun deleteOp(itemId: Long, op: String, createdAt: Long)

    @Query("DELETE FROM feeds")
    suspend fun deleteAllFeeds()

    @Query("DELETE FROM pending_ops")
    suspend fun deleteAllOps()
}
