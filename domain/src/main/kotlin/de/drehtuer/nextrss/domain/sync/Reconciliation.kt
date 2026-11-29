package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.entryTitle

/**
 * What a sync changes locally (feed-sync "Feed metadata sync", "Unread entry sync"), as a pure function of what the
 * server returned and what the device has: the local unread set becomes the server's, except for items read on the
 * device whose read-mark the server has not confirmed yet ([pendingItemIds]).
 */
fun reconcile(
    serverFeeds: List<Feed>,
    serverItems: List<Item>,
    localFeedIds: Set<Long>,
    localItemIds: Set<Long>,
    pendingItemIds: Set<Long>,
): SyncPlan {
    val serverFeedIds = serverFeeds.mapTo(mutableSetOf()) { it.id }
    val items = serverItems
        .filter { it.feedId in serverFeedIds && it.id !in pendingItemIds }
        .map { it.copy(title = entryTitle(it.title)) }
    val keptItemIds = items.mapTo(mutableSetOf()) { it.id }
    return SyncPlan(
        feedsToUpsert = serverFeeds,
        feedIdsToDelete = localFeedIds - serverFeedIds,
        itemsToUpsert = items,
        itemIdsToDelete = localItemIds - keptItemIds - pendingItemIds,
    )
}
