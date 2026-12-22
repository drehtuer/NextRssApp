package de.drehtuer.nextrss.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A Nextcloud News folder. Feeds name it in [FeedEntity.folderId] without a foreign key (design.md §4). */
@Entity(tableName = "folders")
data class FolderEntity(@PrimaryKey val id: Long, val name: String)

@Entity(tableName = "feeds")
data class FeedEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val url: String,
    val faviconLink: String?,
    val folderId: Long?,
)

/**
 * An item, unread or read (design.md §2). The indices serve the foreign key, the list order, the Unread filter with
 * the unread counts, and the Starred filter (design.md §11).
 */
@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(FeedEntity::class, ["id"], ["feedId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("feedId"), Index("pubDate", "id"), Index("unread", "pubDate", "id"), Index("starred")],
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
    // The default is schema 1's, which only held unread items; every write sets the column.
    @ColumnInfo(defaultValue = "1") val unread: Boolean,
)

/**
 * The latest [value] of one [kind] of state change for an item, waiting for delivery (design.md §3). [kind] is the
 * name of a `PendingOp.Kind`. No foreign key to `items`: a sync may delete the item while its op still waits.
 */
@Entity(tableName = "pending_ops", primaryKeys = ["itemId", "kind"])
data class PendingOpEntity(val itemId: Long, val kind: String, val value: Boolean, val createdAt: Long)

data class EntrySummaryRow(
    val itemId: Long,
    val title: String?,
    val feedTitle: String,
    val pubDate: Long,
    val unread: Boolean,
    val starred: Boolean,
)

data class EntryRow(@Embedded val item: ItemEntity, val feedTitle: String)

data class UnreadCountRow(val feedId: Long, val count: Int)
