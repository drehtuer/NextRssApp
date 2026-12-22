package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** entry-filters: which entries a list contains, the list's title and what happens when its source disappears. */
class EntryListTest {
    private val comics = folder(5, "Comics")
    private val feedA = feed(1, "A", folderId = comics.id)
    private val feedB = feed(2, "B", folderId = comics.id)
    private val feedC = feed(3, "C")

    @Test
    fun `the default list is all unread entries (State filters, Sources)`() {
        assertEquals(EntryList(StateFilter.UNREAD, EntrySource.All), EntryList())
        assertEquals(EntryList(), EntryList.DEFAULT)
    }

    @Nested
    inner class StateFilters {
        private val unread = item(10, 1, unread = true)
        private val read = item(11, 1, unread = false)
        private val starredUnread = item(12, 1, unread = true, starred = true)
        private val starredRead = item(13, 1, unread = false, starred = true)

        private fun EntryList.shown() = listOf(unread, read, starredUnread, starredRead).filter { matches(it, feedA) }

        @Test
        fun `the Unread filter shows every unread entry and no read entry (Unread filter)`() {
            assertEquals(listOf(unread, starredUnread), EntryList(StateFilter.UNREAD).shown())
        }

        @Test
        fun `the Read filter shows the read entries and no unread entry (Read filter)`() {
            assertEquals(listOf(read, starredRead), EntryList(StateFilter.READ).shown())
        }

        @Test
        fun `the Starred filter shows starred entries, read or unread (Starred filter)`() {
            assertEquals(listOf(starredUnread, starredRead), EntryList(StateFilter.STARRED).shown())
        }
    }

    @Nested
    inner class Sources {
        private val ofA = item(10, feedA.id)
        private val ofB = item(20, feedB.id)
        private val ofC = item(30, feedC.id)
        private val feeds = mapOf(feedA.id to feedA, feedB.id to feedB, feedC.id to feedC)

        private fun EntryList.shown() = listOf(ofA, ofB, ofC).filter { matches(it, feeds.getValue(it.feedId)) }

        @Test
        fun `all feeds shows the entries of every feed`() {
            assertEquals(listOf(ofA, ofB, ofC), EntryList(source = EntrySource.All).shown())
        }

        @Test
        fun `a folder shows the entries of its feeds and no others (Folder source)`() {
            assertEquals(listOf(ofA, ofB), EntryList(source = EntrySource.Folder(comics.id)).shown())
        }

        @Test
        fun `a feed shows only its own entries (Feed source)`() {
            assertEquals(listOf(ofA), EntryList(source = EntrySource.Feed(feedA.id)).shown())
        }

        @Test
        fun `an item is matched against its own feed only`() {
            assertThrows<IllegalArgumentException> { EntryList().matches(ofA, feedB) }
        }

        @Test
        fun `state filter and source both have to match`() {
            val list = EntryList(StateFilter.READ, EntrySource.Folder(comics.id))
            assertFalse(list.matches(item(10, feedA.id, unread = true), feedA))
            assertFalse(list.matches(item(30, feedC.id, unread = false), feedC))
            assertTrue(list.matches(item(20, feedB.id, unread = false), feedB))
        }
    }

    @Nested
    inner class Resolve {
        private val folders = listOf(comics)
        private val feeds = listOf(feedA, feedB, feedC)

        @ParameterizedTest
        @EnumSource(StateFilter::class)
        fun `a list whose feed disappeared shows all feeds with the same state filter (Feed removed in Nextcloud)`(
            state: StateFilter,
        ) {
            assertEquals(
                EntryList(state, EntrySource.All),
                EntryList(state, EntrySource.Feed(99)).resolve(folders, feeds),
            )
        }

        @ParameterizedTest
        @EnumSource(StateFilter::class)
        fun `a list whose folder disappeared shows all feeds with the same state filter`(state: StateFilter) {
            assertEquals(
                EntryList(state, EntrySource.All),
                EntryList(state, EntrySource.Folder(99)).resolve(folders, feeds),
            )
        }

        @Test
        fun `a list whose source still exists stays as it is`() {
            val lists = listOf(
                EntryList(StateFilter.STARRED, EntrySource.All),
                EntryList(StateFilter.READ, EntrySource.Folder(comics.id)),
                EntryList(StateFilter.UNREAD, EntrySource.Feed(feedC.id)),
            )
            assertEquals(lists, lists.map { it.resolve(folders, feeds) })
        }

        @Test
        fun `a folder id is not a feed id, and a feed id is not a folder id`() {
            val all = EntryList(StateFilter.UNREAD, EntrySource.All)
            assertEquals(all, EntryList(source = EntrySource.Feed(comics.id)).resolve(folders, feeds))
            assertEquals(all, EntryList(source = EntrySource.Folder(feedA.id)).resolve(folders, feeds))
        }
    }

    @Nested
    inner class Title {
        private val folders = listOf(comics)
        private val feeds = listOf(feedA.copy(title = "Example Comic"), feedB)

        @Test
        fun `all feeds is titled All feeds`() {
            assertEquals(ListTitle.AllFeeds, EntryList().title(folders, feeds))
        }

        @Test
        fun `a folder list is titled with the folder name`() {
            assertEquals(
                ListTitle.Named("Comics"),
                EntryList(source = EntrySource.Folder(comics.id)).title(folders, feeds),
            )
        }

        @Test
        fun `a feed list is titled with the feed title (entry-list Title of a feed list)`() {
            assertEquals(
                ListTitle.Named("Example Comic"),
                EntryList(StateFilter.STARRED, EntrySource.Feed(feedA.id)).title(folders, feeds),
            )
        }

        @Test
        fun `a named title carries the name as Nextcloud has it`() {
            assertEquals(
                "Comics",
                (EntryList(source = EntrySource.Folder(comics.id)).title(folders, feeds) as ListTitle.Named).name,
            )
        }

        @Test
        fun `an unknown source is titled like the list it resolves to`() {
            assertEquals(ListTitle.AllFeeds, EntryList(source = EntrySource.Folder(99)).title(folders, feeds))
            assertEquals(ListTitle.AllFeeds, EntryList(source = EntrySource.Feed(99)).title(folders, feeds))
        }
    }

    @Nested
    inner class Serialization {
        private val json = Json

        @Test
        fun `lists are stored and passed as stable JSON`() {
            assertEquals(
                """{"state":"STARRED","source":{"type":"feed","feedId":3}}""",
                json.encodeToString(EntryList.serializer(), EntryList(StateFilter.STARRED, EntrySource.Feed(3))),
            )
            assertEquals(
                """{"state":"READ","source":{"type":"folder","folderId":5}}""",
                json.encodeToString(EntryList.serializer(), EntryList(StateFilter.READ, EntrySource.Folder(5))),
            )
            assertEquals(
                """{"state":"UNREAD","source":{"type":"all"}}""",
                Json { encodeDefaults = true }.encodeToString(EntryList.serializer(), EntryList()),
            )
        }

        @Test
        fun `every list survives a round trip`() {
            val lists = StateFilter.entries.flatMap { state ->
                listOf(EntrySource.All, EntrySource.Folder(5), EntrySource.Feed(3)).map { EntryList(state, it) }
            }
            lists.forEach { list ->
                assertEquals(
                    list,
                    json.decodeFromString(EntryList.serializer(), json.encodeToString(EntryList.serializer(), list)),
                )
            }
        }

        @Test
        fun `missing fields are the defaults`() {
            assertEquals(EntryList(), json.decodeFromString(EntryList.serializer(), "{}"))
        }
    }
}
