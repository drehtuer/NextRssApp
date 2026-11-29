package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class DtoMappingTest {
    private fun resource(name: String) = checkNotNull(javaClass.getResource("/api/$name")).readText()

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
    fun `unread items are read, missing values are absent, and read items are left out`() {
        val items = NextcloudJson.decodeFromString<ItemsResponse>(resource("items.json")).toUnreadItems()
        assertEquals(
            listOf(
                Item(
                    id = 3443, feedId = 39, title = "Episode 42 &amp; more", author = "Ann Artist",
                    url = "https://comic.example.org/episode-42", pubDate = 1367270544,
                    body = """<p><img src="https://comic.example.org/42.png" title="The joke"></p>""",
                    enclosureMime = "image/png", enclosureLink = "https://comic.example.org/42.png", starred = false,
                ),
                Item(
                    id = 3444, feedId = 40, title = null, author = null, url = null, pubDate = 0, body = null,
                    enclosureMime = null, enclosureLink = null, starred = true,
                ),
            ),
            items,
        )
    }

    @Test
    fun `read-marks are sent as itemIds`() {
        assertEquals("""{"itemIds":[1,2]}""", NextcloudJson.encodeToString(ItemIdsRequest.serializer(), ItemIdsRequest(listOf(1, 2))))
    }

    @Test
    fun `a login flow start is read`() {
        val json = """{"poll":{"token":"tok","endpoint":"https://cloud.example.org/login/v2/poll"},"login":"https://cloud.example.org/login/v2/flow/abc"}"""
        val start = NextcloudJson.decodeFromString<LoginFlowResponse>(json).toStart()
        assertEquals(
            de.drehtuer.nextrss.domain.login.LoginFlowStart(
                "https://cloud.example.org/login/v2/flow/abc", "https://cloud.example.org/login/v2/poll", "tok",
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
    fun `mapping a feed keeps a real folder and drops folder 0`() {
        val feeds = FeedsResponse(listOf(FeedDto(1, "https://a/rss", "A", folderId = 7), FeedDto(2, "https://b/rss", "B", folderId = 0))).toFeeds()
        assertEquals(listOf(7L, null), feeds.map { it.folderId })
        assertEquals(emptyList(), FeedsResponse().toFeeds())
    }

    @Test
    fun `mapping items keeps only unread ones and uses the defaults for missing values`() {
        val items = ItemsResponse(listOf(ItemDto(id = 1, feedId = 2), ItemDto(id = 3, feedId = 2, unread = false))).toUnreadItems()
        assertEquals(listOf(Item(1, 2, null, null, null, 0, null, null, null, false)), items)
        assertEquals(emptyList(), ItemsResponse().toUnreadItems())
    }

    @Test
    fun `mapping a login flow start`() {
        val start = LoginFlowResponse(LoginFlowResponse.Poll("tok", "https://c/poll"), "https://c/flow").toStart()
        assertEquals(de.drehtuer.nextrss.domain.login.LoginFlowStart("https://c/flow", "https://c/poll", "tok"), start)
    }

    @Test
    fun `the ids of a read-mark request`() {
        assertEquals(listOf(1L, 2L), ItemIdsRequest(listOf(1, 2)).itemIds)
    }

    @Test
    fun `a granted login never shows its app password`() {
        kotlin.test.assertFalse("secret" in LoginGrantedResponse("https://c", "reader", "secret").toString())
    }
}
