package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.login.InitiateFailure
import de.drehtuer.nextrss.domain.login.InitiateResult
import de.drehtuer.nextrss.domain.login.LoginFlowStart
import de.drehtuer.nextrss.domain.login.PollResult
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import okhttp3.Credentials as BasicAuth
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class NextcloudLoginFlowServiceTest {
    private val https = HttpsServer()
    private val service = Nextcloud.loginFlowService(https.client)
    private val start get() = LoginFlowStart("${https.url}/login/v2/flow/abc", "${https.url}/login/v2/poll", "poll-token")

    @AfterEach
    fun close() = https.close()

    @Nested
    inner class Initiate {
        @Test
        fun `starting the flow posts to login v2 without credentials`() = runTest {
            https.enqueue(body = """{"poll":{"token":"poll-token","endpoint":"${https.url}/login/v2/poll"},"login":"${https.url}/login/v2/flow/abc"}""")

            assertEquals(InitiateResult.Started(start), service.initiate(https.url))

            val request = https.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/index.php/login/v2", request.url.encodedPath)
            assertNull(request.headers["Authorization"])
            assertEquals(NextcloudHttp.USER_AGENT, request.headers["User-Agent"])
        }

        @Test
        fun `a server without login v2 is not Nextcloud (nextcloud-auth Server is not a Nextcloud instance)`() = runTest {
            https.enqueue(code = 404)
            assertEquals(InitiateResult.Failed(InitiateFailure.NotNextcloud), service.initiate(https.url))
        }

        @Test
        fun `a server that answers with something else than the flow is not Nextcloud`() = runTest {
            https.enqueue(body = "<html>Welcome to nginx</html>")
            assertEquals(InitiateResult.Failed(InitiateFailure.NotNextcloud), service.initiate(https.url))
        }

        @Test
        fun `an unreachable server is reported as such`() = runTest {
            val url = https.url
            https.close()
            assertEquals(InitiateResult.Failed(InitiateFailure.Unreachable(ServiceError.Connectivity)), service.initiate(url))
        }
    }

    @Nested
    inner class Poll {
        @Test
        fun `granted access returns the app password, polled with the token as form field`() = runTest {
            https.enqueue(body = """{"server":"${https.url}/","loginName":"reader","appPassword":"secret"}""")

            assertEquals(PollResult.Granted(Credentials(https.url, "reader", "secret")), service.poll(start))

            val request = https.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/login/v2/poll", request.url.encodedPath)
            assertEquals("token=poll-token", request.body?.utf8())
        }

        @Test
        fun `404 means not granted yet (also for an expired flow)`() = runTest {
            https.enqueue(code = 404)
            assertEquals(PollResult.NotYet, service.poll(start))
        }

        @Test
        fun `other status codes are server errors`() = runTest {
            https.enqueue(code = 500)
            assertEquals(PollResult.Failed(ServiceError.Server(500)), service.poll(start))
        }

        @Test
        fun `an unreadable answer is a server error`() = runTest {
            https.enqueue(body = "{}")
            assertEquals(PollResult.Failed(ServiceError.Server(null)), service.poll(start))
        }

        @Test
        fun `a success without a body is a server error`() = runTest {
            https.enqueue(code = 204)
            assertEquals(PollResult.Failed(ServiceError.Server(null)), service.poll(start))
        }

        @Test
        fun `a server that reports a plain HTTP address is refused`() = runTest {
            https.enqueue(body = """{"server":"http://cloud.example.org","loginName":"reader","appPassword":"secret"}""")
            assertEquals(PollResult.Failed(ServiceError.Server(null)), service.poll(start))
        }

        @Test
        fun `an unreachable server is a connectivity failure`() = runTest {
            val pollStart = start
            https.close()
            assertEquals(PollResult.Failed(ServiceError.Connectivity), service.poll(pollStart))
        }
    }

    @Nested
    inner class Revoke {
        private val credentials get() = Credentials(https.url, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

        @Test
        fun `the app password is deleted with an OCS request authenticated by it`() = runTest {
            https.enqueue(code = 200)

            assertEquals(ServiceResult.Success(Unit), service.revokeAppPassword(credentials))

            val request = https.takeRequest()
            assertEquals("DELETE", request.method)
            assertEquals("/ocs/v2.php/core/apppassword", request.url.encodedPath)
            assertEquals("true", request.headers["OCS-APIRequest"])
            assertEquals(BasicAuth.basic(Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD), request.headers["Authorization"])
        }

        @Test
        fun `a rejected app password is an authentication failure`() = runTest {
            https.enqueue(code = 401)
            assertEquals(ServiceResult.Failure(ServiceError.Authentication), service.revokeAppPassword(credentials))
        }
    }
}
