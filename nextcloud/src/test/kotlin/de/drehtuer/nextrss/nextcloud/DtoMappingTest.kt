package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.login.LoginFlowStart
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

class DtoMappingTest {
    private fun resource(name: String) = checkNotNull(javaClass.getResource("/api/$name")).readText()

    @Test
    fun `folders are read with unknown fields ignored`() {
        val folders = NextcloudJson.decodeFromString<FoldersResponse>(resource("folders.json")).toFolders()
        assertEquals(listOf(Folder(4, "Comics"), Folder(7, "News")), folders)
    }

    @Test
    fun `feeds are read with unknown fields ignored, and folder 0 is no folder`() {
        val feeds = NextcloudJson.decodeFromString<FeedsResponse>(resource("feeds.json")).toFeeds()
        assertEquals(
            listOf(
                Feed(39, "Example Comic", "https://comic.example.org/rss", "https://comic.example.org/favicon.ico", 4),
                Feed(40, "Example Blog", "https://blog.example.org/atom.xml", null, null),
                Feed(41, "Old Server", "https://old.example.org/feed", null, null),
            ),
            feeds,
        )
    }

    @Test
    fun `items are read with their read and starred state, and missing values are absent`() {
        val items = NextcloudJson.decodeFromString<ItemsResponse>(resource("items.json")).toItems()
        assertEquals(
            listOf(
                Item(
                    id = 3443,
                    feedId = 39,
                    title = "Episode 42 &amp; more",
                    author = "Ann Artist",
                    url = "https://comic.example.org/episode-42",
                    pubDate = 1367270544,
                    body = """<p><img src="https://comic.example.org/42.png" title="The joke"></p>""",
                    enclosureMime = "image/png",
                    enclosureLink = "https://comic.example.org/42.png",
                    unread = true,
                    starred = false,
                ),
                item(id = 3444, feedId = 40, unread = true, starred = true),
                item(id = 3445, feedId = 40, unread = false).copy(title = "Already read", pubDate = 1367270000),
                Item(
                    id = 3446,
                    feedId = 40,
                    title = "Read and starred",
                    author = "Bo Blogger",
                    url = "https://blog.example.org/2013/04/kept",
                    pubDate = 1367269000,
                    body = "<p>Worth keeping.</p>",
                    enclosureMime = null,
                    enclosureLink = null,
                    unread = false,
                    starred = true,
                ),
            ),
            items,
        )
    }

    @Test
    fun `an answer without its list cannot be read, so it is never taken for an empty list`() {
        // What News answers to an item query it refuses, with HTTP 200 (api-v1-3.md, "Get items").
        val refusal = """{"message":"Setting getRead on an already filtered list is not allowed!"}"""
        val decoders = listOf<(String) -> Any>(
            { NextcloudJson.decodeFromString<FoldersResponse>(it) },
            { NextcloudJson.decodeFromString<FeedsResponse>(it) },
            { NextcloudJson.decodeFromString<ItemsResponse>(it) },
        )
        for (decode in decoders) {
            assertInstanceOf(SerializationException::class.java, runCatching { decode(refusal) }.exceptionOrNull())
        }
    }

    @Test
    fun `empty lists are read as empty`() {
        val folders = NextcloudJson.decodeFromString<FoldersResponse>("""{"folders":[]}""")
        assertEquals(emptyList<Folder>(), folders.toFolders())
        assertEquals(emptyList<Feed>(), NextcloudJson.decodeFromString<FeedsResponse>("""{"feeds":[]}""").toFeeds())
        assertEquals(emptyList<Item>(), NextcloudJson.decodeFromString<ItemsResponse>("""{"items":[]}""").toItems())
    }

    @Test
    fun `state changes are sent as itemIds`() {
        val json = NextcloudJson.encodeToString(ItemIdsRequest.serializer(), ItemIdsRequest(listOf(1, 2)))
        assertEquals("""{"itemIds":[1,2]}""", json)
    }

    @Test
    fun `a login flow start is read`() {
        val json = """{"poll":{"token":"tok","endpoint":"https://cloud.example.org/login/v2/poll"},""" +
            """"login":"https://cloud.example.org/login/v2/flow/abc"}"""
        val start = NextcloudJson.decodeFromString<LoginFlowResponse>(json).toStart()
        assertEquals(
            LoginFlowStart(
                "https://cloud.example.org/login/v2/flow/abc",
                "https://cloud.example.org/login/v2/poll",
                "tok",
            ),
            start,
        )
    }

    @Test
    fun `granted login credentials are read`() {
        val json = """{"server":"https://cloud.example.org","loginName":"reader","appPassword":"secret"}"""
        val granted = NextcloudJson.decodeFromString<LoginGrantedResponse>(json)
        assertEquals(LoginGrantedResponse("https://cloud.example.org", "reader", "secret"), granted)
    }

    @Test
    fun `mapping folders keeps their ids and names`() {
        val folders = FoldersResponse(listOf(FolderDto(1, "A"), FolderDto(2, "B"))).toFolders()
        assertEquals(listOf(Folder(1, "A"), Folder(2, "B")), folders)
    }

    @Test
    fun `mapping a feed keeps a real folder and drops folder 0`() {
        val feeds = FeedsResponse(
            listOf(FeedDto(1, "https://a/rss", "A", folderId = 7), FeedDto(2, "https://b/rss", "B", folderId = 0)),
        ).toFeeds()
        assertEquals(listOf(7L, null), feeds.map { it.folderId })
    }

    @Test
    fun `mapping items keeps read ones and their flags, and uses the defaults for missing values`() {
        val items = ItemsResponse(
            listOf(ItemDto(id = 1, feedId = 2), ItemDto(id = 3, feedId = 2, unread = false, starred = true)),
        ).toItems()
        assertEquals(listOf(item(id = 1, feedId = 2), item(id = 3, feedId = 2, unread = false, starred = true)), items)
    }

    @Test
    fun `mapping a login flow start`() {
        val start = LoginFlowResponse(LoginFlowResponse.Poll("tok", "https://c/poll"), "https://c/flow").toStart()
        assertEquals(LoginFlowStart("https://c/flow", "https://c/poll", "tok"), start)
    }

    @Test
    fun `the ids of a state change request`() {
        assertEquals(listOf(1L, 2L), ItemIdsRequest(listOf(1, 2)).itemIds)
    }

    @Test
    fun `a granted login never shows its app password`() {
        assertFalse("secret" in LoginGrantedResponse("https://c", "reader", "secret").toString())
    }

    private fun item(id: Long, feedId: Long, unread: Boolean = true, starred: Boolean = false) =
        Item(id, feedId, null, null, null, 0, null, null, null, unread, starred)
}
