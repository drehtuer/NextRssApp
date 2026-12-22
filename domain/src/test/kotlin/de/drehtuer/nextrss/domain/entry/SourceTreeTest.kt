package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The drawer (entry-list "Choosing the source") and the unread counts per source (entry-filters). */
class SourceTreeTest {
    private val news = folder(7, "News")
    private val comics = folder(5, "comics")
    private val empty = folder(9, "Archive")

    private val comicA = feed(1, "Example Comic", folderId = comics.id)
    private val comicB = feed(2, "another comic", folderId = comics.id)
    private val newsC = feed(3, "Daily", folderId = news.id)
    private val loneD = feed(4, "Zed")
    private val loneE = feed(6, "Blog")
    private val orphan = feed(8, "Moved", folderId = 99)

    private val tree = sourceTree(
        folders = listOf(news, comics, empty),
        feeds = listOf(comicA, comicB, newsC, loneD, loneE, orphan),
        unreadCounts = mapOf(comicA.id to 4, comicB.id to 1, newsC.id to 2, loneD.id to 3, orphan.id to 5, 42L to 100),
    )

    @Test
    fun `folders hold their feeds, and feeds without a known folder stand on their own`() {
        assertEquals(
            SourceTree(
                allUnread = 15,
                folders = listOf(
                    FolderNode(empty, 0, emptyList()),
                    FolderNode(comics, 5, listOf(FeedNode(comicB, 1), FeedNode(comicA, 4))),
                    FolderNode(news, 2, listOf(FeedNode(newsC, 2))),
                ),
                feedsWithoutFolder = listOf(FeedNode(loneE, 0), FeedNode(orphan, 5), FeedNode(loneD, 3)),
            ),
            tree,
        )
    }

    @Test
    fun `the drawer lists All feeds, then each folder with its feeds, then the feeds without a folder`() {
        assertEquals(
            listOf(
                SourceRow(EntrySource.All, ListTitle.AllFeeds, 15, level = 0),
                SourceRow(EntrySource.Folder(empty.id), ListTitle.Named("Archive"), 0, level = 0),
                SourceRow(EntrySource.Folder(comics.id), ListTitle.Named("comics"), 5, level = 0),
                SourceRow(EntrySource.Feed(comicB.id), ListTitle.Named("another comic"), 1, level = 1),
                SourceRow(EntrySource.Feed(comicA.id), ListTitle.Named("Example Comic"), 4, level = 1),
                SourceRow(EntrySource.Folder(news.id), ListTitle.Named("News"), 2, level = 0),
                SourceRow(EntrySource.Feed(newsC.id), ListTitle.Named("Daily"), 2, level = 1),
                SourceRow(EntrySource.Feed(loneE.id), ListTitle.Named("Blog"), 0, level = 0),
                SourceRow(EntrySource.Feed(orphan.id), ListTitle.Named("Moved"), 5, level = 0),
                SourceRow(EntrySource.Feed(loneD.id), ListTitle.Named("Zed"), 3, level = 0),
            ),
            tree.rows,
        )
    }

    @Test
    fun `the drawer shows each feed's unread count (entry-list Counts in the drawer)`() {
        assertEquals(4, tree.rows.single { it.source == EntrySource.Feed(comicA.id) }.unreadCount)
    }

    @Test
    fun `reading lowers the counts of the feed, its folder and all feeds (entry-filters Count after reading)`() {
        val before = sourceTree(listOf(comics), listOf(comicA), mapOf(comicA.id to 3))
        val after = sourceTree(listOf(comics), listOf(comicA), mapOf(comicA.id to 2))
        assertEquals(listOf(3, 3, 3), before.rows.map { it.unreadCount })
        assertEquals(listOf(2, 2, 2), after.rows.map { it.unreadCount })
    }

    @Test
    fun `names that are equal but for case are ordered by id`() {
        val first = folder(1, "Same")
        val second = folder(2, "same")
        val feedFirst = feed(3, "x")
        val feedSecond = feed(4, "X")
        val tree = sourceTree(listOf(second, first), listOf(feedSecond, feedFirst), emptyMap())
        assertEquals(listOf(first, second), tree.folders.map { it.folder })
        assertEquals(listOf(feedFirst, feedSecond), tree.feedsWithoutFolder.map { it.feed })
    }

    @Test
    fun `without folders and feeds there is only All feeds (home-widget Placed while logged out)`() {
        val tree = sourceTree(emptyList(), emptyList(), emptyMap())
        assertEquals(SourceTree(0, emptyList(), emptyList()), tree)
        assertEquals(listOf(SourceRow(EntrySource.All, ListTitle.AllFeeds, 0, level = 0)), tree.rows)
    }
}
