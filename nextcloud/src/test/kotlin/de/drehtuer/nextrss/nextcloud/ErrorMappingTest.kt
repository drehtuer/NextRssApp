package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class ErrorMappingTest {
    private val https = HttpsServer { readTimeout(Duration.ofMillis(200)) }
    private fun service(serverUrl: String = https.url, client: okhttp3.OkHttpClient = https.client) =
        Nextcloud.newsService(client) { Credentials(serverUrl, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD) }

    @AfterEach
    fun close() = https.close()

    @Test
    fun `401 is an authentication failure`() = runTest {
        https.enqueue(code = 401)
        https.enqueue(code = 401)
        assertEquals(ServiceResult.Failure(ServiceError.Authentication), service().feeds())
        assertEquals(ServiceResult.Failure(ServiceError.Authentication), service().markRead(listOf(1)))
    }

    @Test
    fun `other error codes are server errors with their status`() = runTest {
        https.enqueue(code = 500)
        https.enqueue(code = 404)
        assertEquals(ServiceResult.Failure(ServiceError.Server(500)), service().unreadItems())
        assertEquals(ServiceResult.Failure(ServiceError.Server(404)), service().markRead(listOf(1)))
    }

    @Test
    fun `a response the app cannot read is a server error`() = runTest {
        https.enqueue(body = "<html>maintenance</html>")
        assertEquals(ServiceResult.Failure(ServiceError.Server(null)), service().feeds())
    }

    @Test
    fun `a timeout is a connectivity failure`() = runTest {
        https.enqueue(MockResponse.Builder().body("""{"feeds":[]}""").headersDelay(2, TimeUnit.SECONDS).build())
        assertEquals(ServiceResult.Failure(ServiceError.Connectivity), service().feeds())
    }

    @Test
    fun `an unreachable server is a connectivity failure`() = runTest {
        val url = https.url
        https.close()
        assertEquals(ServiceResult.Failure(ServiceError.Connectivity), service(url).feeds())
    }

    @Test
    fun `a certificate the device does not trust is a connectivity failure and sends no credentials (nextcloud-auth Certificate invalid)`() = runTest {
        https.enqueue(body = """{"feeds":[]}""")
        val systemTrustOnly = NextcloudHttp.client()
        assertEquals(ServiceResult.Failure(ServiceError.Connectivity), service(client = systemTrustOnly).feeds())
        assertEquals(0, https.server.requestCount)
    }

    @Test
    fun `plain HTTP is never used, not even when the server URL asks for it`() = runTest {
        MockWebServer().use { plain ->
            plain.start()
            plain.enqueue(MockResponse.Builder().body("""{"feeds":[]}""").build())
            val result = service(serverUrl = plain.url("/").toString().trimEnd('/')).feeds()
            assertEquals(ServiceResult.Failure(ServiceError.Connectivity), result)
            assertEquals(0, plain.requestCount)
        }
    }

    @Test
    fun `a redirect from HTTPS to plain HTTP is not followed`() = runTest {
        https.enqueue(301, "", "Location" to "http://insecure.example.org/feeds")
        assertEquals(ServiceResult.Failure(ServiceError.Server(301)), service().feeds())
    }
}
