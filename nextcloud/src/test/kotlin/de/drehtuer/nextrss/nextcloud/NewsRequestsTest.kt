package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.RECENT_ITEM_COUNT
import kotlinx.coroutines.test.runTest
import mockwebserver3.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** The requests of phase 2 (feed-sync "Feed and folder sync", "Entry sync", "State changes delivered first"). */
class NewsRequestsTest {
    private val https = HttpsServer()
    private var credentials: Credentials? = Credentials(https.url, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val service = Nextcloud.newsService(https.client) { credentials }
    private val api = "/index.php/apps/news/api/v1-3"
    private val basicAuth = okhttp3.Credentials.basic(Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

    @AfterEach
    fun close() = https.close()

    @Test
    fun `folders are requested with GET and Basic auth`() = runTest {
        https.enqueue(body = """{"folders":[{"id":4,"name":"Comics"},{"id":7,"name":"News"}]}""")

        assertEquals(ServiceResult.Success(listOf(Folder(4, "Comics"), Folder(7, "News"))), service.folders())

        val request = https.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("$api/folders", request.url.encodedPath)
        assertEquals(null, request.url.encodedQuery)
        assertEquals(basicAuth, request.headers["Authorization"])
        assertEquals(NextcloudHttp.USER_AGENT, request.headers["User-Agent"])
    }

    @Test
    fun `unread items keep the server's read and starred state`() = runTest {
        https.enqueue(body = """{"items":[{"id":5,"feedId":1,"unread":true,"starred":true}]}""")

        val items = assertSuccess(service.unreadItems())

        assertEquals(listOf(item(5, unread = true, starred = true)), items)
        assertEquals(itemQuery(type = "3", getRead = "false", batchSize = "-1"), query(https.takeRequest()))
    }

    @Test
    fun `the recent items are the newest of all feeds, read or not, in one batch of the limit`() = runTest {
        https.enqueue(
            body = """{"items":[{"id":9,"feedId":1,"unread":false,"starred":false},""" +
                """{"id":8,"feedId":2,"unread":true,"starred":true}]}""",
        )

        val items = assertSuccess(service.recentItems(RECENT_ITEM_COUNT))

        assertEquals(listOf(item(9, unread = false), item(8, feedId = 2, unread = true, starred = true)), items)
        val request = https.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("$api/items", request.url.encodedPath)
        assertEquals(basicAuth, request.headers["Authorization"])
        assertEquals(itemQuery(type = "3", getRead = "true", batchSize = "200"), query(request))
    }

    @Test
    fun `the recent window is the limit the caller asks for`() = runTest {
        https.enqueue(body = """{"items":[]}""")

        assertEquals(ServiceResult.Success(emptyList<Item>()), service.recentItems(7))

        assertEquals(itemQuery(type = "3", getRead = "true", batchSize = "7"), query(https.takeRequest()))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, -1])
    fun `a recent window that is not positive is a programming error and sends nothing`(limit: Int) = runTest {
        assertThrows<IllegalArgumentException> { service.recentItems(limit) }
        assertEquals(0, https.server.requestCount)
    }

    @Test
    fun `the starred items are requested read or not, all at once`() = runTest {
        https.enqueue(body = """{"items":[{"id":3,"feedId":1,"unread":false,"starred":true}]}""")

        val items = assertSuccess(service.starredItems())

        assertEquals(listOf(item(3, unread = false, starred = true)), items)
        val request = https.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("$api/items", request.url.encodedPath)
        assertEquals(basicAuth, request.headers["Authorization"])
        assertEquals(itemQuery(type = "2", getRead = "true", batchSize = "-1"), query(request))
    }

    @ParameterizedTest
    @ValueSource(strings = ["read", "unread", "star", "unstar"])
    fun `a state change is one POST with the item ids`(action: String) = runTest {
        https.enqueue(code = 200)

        assertEquals(ServiceResult.Success(Unit), change(action)(listOf(10L, 11L)))

        val request = https.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("$api/items/$action/multiple", request.url.encodedPath)
        assertEquals(null, request.url.encodedQuery)
        assertEquals("""{"itemIds":[10,11]}""", request.body?.utf8())
        assertEquals("application/json; charset=utf-8", request.headers["Content-Type"])
        assertEquals(basicAuth, request.headers["Authorization"])
    }

    @ParameterizedTest
    @ValueSource(strings = ["read", "unread", "star", "unstar"])
    fun `a state change for no items sends nothing`(action: String) = runTest {
        assertEquals(ServiceResult.Success(Unit), change(action)(emptyList()))
        assertEquals(0, https.server.requestCount)
    }

    @ParameterizedTest
    @ValueSource(strings = ["read", "unread", "star", "unstar"])
    fun `a state change fails as unauthenticated on 401, as a server error otherwise`(action: String) = runTest {
        https.enqueue(code = 401)
        https.enqueue(code = 500)

        assertEquals(ServiceResult.Failure(ServiceError.Authentication), change(action)(listOf(1L)))
        assertEquals(ServiceResult.Failure(ServiceError.Server(500)), change(action)(listOf(1L)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["folders", "recent", "starred"])
    fun `a download fails as unauthenticated on 401, as a server error otherwise`(download: String) = runTest {
        https.enqueue(code = 401)
        https.enqueue(code = 404)

        assertEquals(ServiceResult.Failure(ServiceError.Authentication), download(download))
        assertEquals(ServiceResult.Failure(ServiceError.Server(404)), download(download))
    }

    @ParameterizedTest
    @ValueSource(strings = ["folders", "feeds", "unread", "recent", "starred"])
    fun `a download answered without its list is a server error, not an empty list`(download: String) = runTest {
        https.enqueue(body = """{"message":"Setting getRead on an already filtered list is not allowed!"}""")

        assertEquals(ServiceResult.Failure(ServiceError.Server(null)), download(download))
    }

    @Test
    fun `without credentials nothing is sent and every request fails as unauthenticated`() = runTest {
        credentials = null
        val unauthenticated = ServiceResult.Failure(ServiceError.Authentication)

        for (download in listOf("folders", "recent", "starred")) assertEquals(unauthenticated, download(download))
        for (action in listOf("unread", "star", "unstar")) assertEquals(unauthenticated, change(action)(listOf(1L)))
        assertEquals(0, https.server.requestCount)
    }

    private fun change(action: String): suspend (Collection<Long>) -> ServiceResult<Unit> = when (action) {
        "read" -> service::markRead
        "unread" -> service::markUnread
        "star" -> service::star
        "unstar" -> service::unstar
        else -> error("unknown action $action")
    }

    private suspend fun download(name: String): ServiceResult<List<Any>> = when (name) {
        "folders" -> service.folders()
        "feeds" -> service.feeds()
        "unread" -> service.unreadItems()
        "recent" -> service.recentItems(RECENT_ITEM_COUNT)
        "starred" -> service.starredItems()
        else -> error("unknown download $name")
    }

    private fun <T> assertSuccess(result: ServiceResult<T>): T {
        assertInstanceOf(ServiceResult.Success::class.java, result)
        return (result as ServiceResult.Success<T>).value
    }

    private fun query(request: RecordedRequest): Map<String, String?> =
        request.url.queryParameterNames.associateWith { request.url.queryParameter(it) }

    private fun itemQuery(type: String, getRead: String, batchSize: String) =
        mapOf("type" to type, "id" to "0", "getRead" to getRead, "batchSize" to batchSize)

    private fun item(id: Long, feedId: Long = 1, unread: Boolean, starred: Boolean = false) =
        Item(id, feedId, null, null, null, 0, null, null, null, unread, starred)
}
