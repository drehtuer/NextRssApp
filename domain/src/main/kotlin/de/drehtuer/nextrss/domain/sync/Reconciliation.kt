package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.entryTitle

/** What the server returned in one sync. */
data class ServerSnapshot(
    val folders: List<Folder>,
    val feeds: List<Feed>,
    val unreadItems: List<Item>,
    val recentItems: List<Item>,
    val starredItems: List<Item>,
)

/** What the device has when the sync applies its plan: the stored ids and the changes not yet delivered. */
data class LocalSnapshot(
    val folderIds: Set<Long>,
    val feedIds: Set<Long>,
    val itemIds: Set<Long>,
    val pendingOps: List<PendingOp>,
)

/**
 * What a sync changes locally (feed-sync "Entry sync", "Feed and folder sync"), as a pure function: the local folders
 * and feeds become the server's, and the local items become the union of its unread, recent and starred items, merged
 * by id. A [PendingOp] overrides the server's value of its kind, so a change the server has not confirmed yet is not
 * undone, while the item's other fields are still updated. Items with a pending op are never deleted, even outside the
 * window; they leave on the first sync after delivery.
 */
fun reconcile(server: ServerSnapshot, local: LocalSnapshot): SyncPlan {
    val serverFolderIds = server.folders.mapTo(mutableSetOf()) { it.id }
    val serverFeedIds = server.feeds.mapTo(mutableSetOf()) { it.id }
    val pendingByItem = local.pendingOps.groupBy { it.itemId }
    val items = (server.unreadItems + server.recentItems + server.starredItems)
        .distinctBy { it.id }
        .filter { it.feedId in serverFeedIds }
        .map { item -> pendingByItem[item.id].orEmpty().fold(item.copy(title = entryTitle(item.title)), ::withPending) }
    val keptItemIds = items.mapTo(mutableSetOf()) { it.id } + pendingByItem.keys
    return SyncPlan(
        feedsToUpsert = server.feeds,
        feedIdsToDelete = local.feedIds - serverFeedIds,
        itemsToUpsert = items,
        itemIdsToDelete = local.itemIds - keptItemIds,
        foldersToUpsert = server.folders,
        folderIdsToDelete = local.folderIds - serverFolderIds,
    )
}

private fun withPending(item: Item, op: PendingOp): Item = when (op.kind) {
    PendingOp.Kind.READ -> item.copy(unread = !op.value)
    PendingOp.Kind.STARRED -> item.copy(starred = op.value)
}
