package de.drehtuer.nextrss.domain.entry

/** A feed in the drawer with its unread count. */
data class FeedNode(val feed: Feed, val unreadCount: Int)

/** A folder in the drawer with its feeds; its count is the sum of theirs. */
data class FolderNode(val folder: Folder, val unreadCount: Int, val feeds: List<FeedNode>)

/** A row of the drawer: the [source] it chooses, its [title] and count, and its indentation [level] (0 or 1). */
data class SourceRow(val source: EntrySource, val title: ListTitle, val unreadCount: Int, val level: Int)

/**
 * The sources a list can show (entry-list "Choosing the source"): all feeds with the total unread count, the folders
 * with their feeds, and the feeds without a folder.
 */
data class SourceTree(val allUnread: Int, val folders: List<FolderNode>, val feedsWithoutFolder: List<FeedNode>) {
    /** The drawer's rows in order: All feeds, each folder followed by its feeds, then the feeds without a folder. */
    val rows: List<SourceRow>
        get() = buildList {
            add(SourceRow(EntrySource.All, ListTitle.AllFeeds, allUnread, level = 0))
            folders.forEach { node ->
                add(
                    SourceRow(
                        EntrySource.Folder(node.folder.id),
                        ListTitle.Named(node.folder.name),
                        node.unreadCount,
                        level = 0,
                    ),
                )
                node.feeds.forEach { add(it.row(level = 1)) }
            }
            feedsWithoutFolder.forEach { add(it.row(level = 0)) }
        }

    private fun FeedNode.row(level: Int) =
        SourceRow(EntrySource.Feed(feed.id), ListTitle.Named(feed.title), unreadCount, level)
}

/**
 * Builds the drawer from the stored [folders] and [feeds] and the [unreadCounts] per feed id. Folders and feeds are
 * ordered by name, ignoring case, then by id. A feed whose folder is not among [folders] is listed with the feeds
 * without a folder. Counts of feeds that are not among [feeds] are ignored.
 */
fun sourceTree(folders: Collection<Folder>, feeds: Collection<Feed>, unreadCounts: Map<Long, Int>): SourceTree {
    val folderIds = folders.mapTo(mutableSetOf()) { it.id }
    val nodes = feeds
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Feed::title).thenBy(Feed::id))
        .map { FeedNode(it, unreadCounts[it.id] ?: 0) }
    val byFolder = nodes.groupBy { node -> node.feed.folderId?.takeIf { it in folderIds } }
    val folderNodes = folders
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Folder::name).thenBy(Folder::id))
        .map { folder ->
            val feedsOfFolder = byFolder[folder.id].orEmpty()
            FolderNode(folder, feedsOfFolder.sumOf { it.unreadCount }, feedsOfFolder)
        }
    return SourceTree(nodes.sumOf { it.unreadCount }, folderNodes, byFolder[null].orEmpty())
}
