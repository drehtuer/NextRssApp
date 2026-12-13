package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import okhttp3.Credentials as BasicAuth
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class NextcloudNewsServiceTest {
    private val https = HttpsServer()
    private var credentials: Credentials? = Credentials(https.url, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val service = Nextcloud.newsService(https.client) { credentials }
    private val api = "/index.php/apps/news/api/v1-3"

    @AfterEach
    fun close() = https.close()

    @Test
    fun `feeds are requested with Basic auth and the app's user agent`() = runTest {
        https.enqueue(body = """{"feeds":[{"id":1,"url":"https://a.example.org/rss","title":"A","folderId":3}]}""")

        assertEquals(ServiceResult.Success(listOf(Feed(1, "A", "https://a.example.org/rss", null, 3))), service.feeds())

        val request = https.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("$api/feeds", request.url.encodedPath)
        assertEquals(BasicAuth.basic(Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD), request.headers["Authorization"])
        assertEquals(NextcloudHttp.USER_AGENT, request.headers["User-Agent"])
    }

    @Test
    fun `all unread items of all feeds are requested in one batch`() = runTest {
        https.enqueue(body = """{"items":[{"id":5,"feedId":1,"title":"T","pubDate":7,"unread":true}]}""")

        val items = assertIs<ServiceResult.Success<List<de.drehtuer.nextrss.domain.entry.Item>>>(service.unreadItems()).value

        assertEquals(listOf(5L), items.map { it.id })
        val url = https.takeRequest().url
        assertEquals("$api/items", url.encodedPath)
        assertEquals(mapOf("type" to "3", "id" to "0", "getRead" to "false", "batchSize" to "-1"), url.queryParameterNames.associateWith { url.queryParameter(it) })
    }

    @Test
    fun `read-marks are sent as one POST with the item ids`() = runTest {
        https.enqueue(code = 200)

        assertEquals(ServiceResult.Success(Unit), service.markRead(listOf(10, 11)))

        val request = https.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("$api/items/read/multiple", request.url.encodedPath)
        assertEquals("""{"itemIds":[10,11]}""", request.body?.utf8())
        assertEquals("application/json; charset=utf-8", request.headers["Content-Type"])
    }

    @Test
    fun `marking nothing read sends nothing`() = runTest {
        assertEquals(ServiceResult.Success(Unit), service.markRead(emptyList()))
        assertEquals(0, https.server.requestCount)
    }

    @Test
    fun `without credentials nothing is sent and the request fails as unauthenticated`() = runTest {
        credentials = null
        assertEquals(ServiceResult.Failure(ServiceError.Authentication), service.feeds())
        assertEquals(ServiceResult.Failure(ServiceError.Authentication), service.unreadItems())
        assertEquals(ServiceResult.Failure(ServiceError.Authentication), service.markRead(listOf(1)))
        assertEquals(0, https.server.requestCount)
    }

    @Test
    fun `an instance in a subdirectory is addressed below it`() = runTest {
        credentials = credentials?.copy(serverUrl = "${https.url}/nextcloud")
        https.enqueue(body = """{"feeds":[]}""")
        service.feeds()
        assertEquals("/nextcloud$api/feeds", https.takeRequest().url.encodedPath)
    }

    @Test
    fun `responses are never cached`() = runTest {
        assertNull(https.client.cache)
        repeat(2) { https.enqueue(200, """{"feeds":[]}""", "Cache-Control" to "max-age=3600") }
        service.feeds()
        service.feeds()
        assertEquals(2, https.server.requestCount)
    }
}
