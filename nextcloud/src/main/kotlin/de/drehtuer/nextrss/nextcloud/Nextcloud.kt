package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.login.InitiateFailure
import de.drehtuer.nextrss.domain.login.InitiateResult
import de.drehtuer.nextrss.domain.login.LoginFlowService
import de.drehtuer.nextrss.domain.login.LoginFlowStart
import de.drehtuer.nextrss.domain.login.PollResult
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.NewsService
import java.io.IOException
import java.time.Duration
import kotlinx.serialization.SerializationException
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response as OkHttpResponse
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import retrofit2.http.Tag
import retrofit2.http.Url

/** The HTTP client for the Nextcloud instance (design.md §5): HTTPS only, no cache, credentials per request. */
object NextcloudHttp {
    /** Nextcloud shows it in the list of devices and sessions. */
    const val USER_AGENT = "NextRss (Android)"

    /** [configure] is applied last; tests use it to trust their server's certificate. */
    fun client(configure: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        // A redirect from HTTPS to plain HTTP is returned as it is, not followed.
        .followSslRedirects(false)
        .connectTimeout(Duration.ofSeconds(15))
        .readTimeout(Duration.ofSeconds(30))
        .addInterceptor(::authenticate)
        .addNetworkInterceptor(::httpsOnly)
        .apply(configure)
        .build()

    /** Adds Basic auth for the [Credentials] the request is tagged with; requests without a tag go without. */
    private fun authenticate(chain: Interceptor.Chain): OkHttpResponse {
        val request = chain.request()
        val credentials = request.tag(Credentials::class.java) ?: return chain.proceed(withUserAgent(request))
        val authorization = okhttp3.Credentials.basic(credentials.loginName, credentials.appPassword)
        return chain.proceed(withUserAgent(request).newBuilder().header("Authorization", authorization).build())
    }

    private fun withUserAgent(request: okhttp3.Request) = request.newBuilder().header("User-Agent", USER_AGENT).build()

    /** Refuses anything but HTTPS on the wire, so no request, redirect or credential ever goes out in plain text. */
    private fun httpsOnly(chain: Interceptor.Chain): OkHttpResponse {
        if (!chain.request().url.isHttps) throw IOException("plain HTTP refused: ${chain.request().url.host}")
        return chain.proceed(chain.request())
    }
}

/** Creates the services of the Nextcloud instance on top of a client from [NextcloudHttp]. */
object Nextcloud {
    fun newsService(client: OkHttpClient, credentials: () -> Credentials?): NewsService =
        NextcloudNewsService(retrofit(client).create(NewsApi::class.java), credentials)

    fun loginFlowService(client: OkHttpClient): LoginFlowService =
        NextcloudLoginFlowService(retrofit(client).create(LoginApi::class.java))

    // Every call passes its absolute URL, built from the server URL; the base URL is never used.
    private fun retrofit(client: OkHttpClient) = Retrofit.Builder()
        .baseUrl("https://nextcloud.invalid/")
        .client(client)
        .addConverterFactory(NextcloudJson.asConverterFactory("application/json".toMediaType()))
        .build()
}

private interface NewsApi {
    @GET
    suspend fun feeds(@Url url: String, @Tag credentials: Credentials): FeedsResponse

    @GET
    suspend fun items(
        @Url url: String,
        @Query("type") type: Int,
        @Query("id") id: Long,
        @Query("getRead") getRead: Boolean,
        @Query("batchSize") batchSize: Int,
        @Tag credentials: Credentials,
    ): ItemsResponse

    @PUT
    suspend fun markRead(@Url url: String, @Body body: ItemIdsRequest, @Tag credentials: Credentials): Response<Unit>
}

private interface LoginApi {
    @POST
    suspend fun initiate(@Url url: String): LoginFlowResponse

    @FormUrlEncoded
    @POST
    suspend fun poll(@Url url: String, @Field("token") token: String): Response<LoginGrantedResponse>

    @DELETE
    suspend fun revoke(
        @Url url: String,
        @Header("OCS-APIRequest") ocsApiRequest: String,
        @Tag credentials: Credentials,
    ): Response<Unit>
}

/** News API v1-3 (https://nextcloud.github.io/news/api/api-v1-3/). */
private class NextcloudNewsService(private val api: NewsApi, private val credentials: () -> Credentials?) : NewsService {
    override suspend fun feeds(): ServiceResult<List<Feed>> = authenticated { c ->
        api.feeds("${base(c)}/feeds", c).toFeeds()
    }

    // type 3 = all items of all feeds, id 0 = no particular feed or folder, batchSize -1 = all at once.
    override suspend fun unreadItems(): ServiceResult<List<Item>> = authenticated { c ->
        api.items("${base(c)}/items", type = 3, id = 0, getRead = false, batchSize = -1, credentials = c).toUnreadItems()
    }

    override suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit> {
        if (itemIds.isEmpty()) return ServiceResult.Success(Unit)
        return authenticated { c -> api.markRead("${base(c)}/items/read/multiple", ItemIdsRequest(itemIds.toList()), c).orThrow() }
    }

    private fun base(c: Credentials) = "${c.serverUrl}/index.php/apps/news/api/v1-3"

    private suspend fun <T> authenticated(block: suspend (Credentials) -> T): ServiceResult<T> {
        val current = credentials() ?: return ServiceResult.Failure(ServiceError.Authentication)
        return request { block(current) }
    }
}

/** Nextcloud Login Flow v2 (https://docs.nextcloud.com/server/latest/developer_manual/client_apis/LoginFlow/). */
private class NextcloudLoginFlowService(private val api: LoginApi) : LoginFlowService {
    override suspend fun initiate(serverUrl: String): InitiateResult = try {
        InitiateResult.Started(api.initiate("$serverUrl/index.php/login/v2").toStart())
    } catch (_: HttpException) {
        InitiateResult.Failed(InitiateFailure.NotNextcloud)
    } catch (_: SerializationException) {
        InitiateResult.Failed(InitiateFailure.NotNextcloud)
    } catch (_: IOException) {
        InitiateResult.Failed(InitiateFailure.Unreachable(ServiceError.Connectivity))
    }

    override suspend fun poll(start: LoginFlowStart): PollResult {
        val response = when (val result = request { api.poll(start.pollEndpoint, start.pollToken) }) {
            is ServiceResult.Success -> result.value
            is ServiceResult.Failure -> return PollResult.Failed(result.error)
        }
        if (response.code() == HTTP_NOT_FOUND) return PollResult.NotYet
        if (!response.isSuccessful) return PollResult.Failed(httpError(response.code()))
        val granted = response.body() ?: return PollResult.Failed(ServiceError.Server(null))
        // The address the server reports for itself must be HTTPS too.
        val server = ServerUrl.parse(granted.server) as? ServerUrl.Valid ?: return PollResult.Failed(ServiceError.Server(null))
        return PollResult.Granted(Credentials(server.url, granted.loginName, granted.appPassword))
    }

    override suspend fun revokeAppPassword(credentials: Credentials): ServiceResult<Unit> = request {
        api.revoke("${credentials.serverUrl}/ocs/v2.php/core/apppassword", ocsApiRequest = "true", credentials = credentials).orThrow()
    }
}

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_NOT_FOUND = 404

/** Runs a request and maps its failure (design.md §5, tasks.md 5.4). */
private suspend fun <T> request(block: suspend () -> T): ServiceResult<T> = try {
    ServiceResult.Success(block())
} catch (e: HttpException) {
    ServiceResult.Failure(httpError(e.code()))
} catch (_: SerializationException) {
    ServiceResult.Failure(ServiceError.Server(null))
} catch (_: IOException) {
    // No network, timeouts, refused connections and TLS failures (SSLException is an IOException).
    ServiceResult.Failure(ServiceError.Connectivity)
}

private fun httpError(code: Int): ServiceError =
    if (code == HTTP_UNAUTHORIZED) ServiceError.Authentication else ServiceError.Server(code)

private fun Response<Unit>.orThrow() {
    if (!isSuccessful) throw HttpException(this)
}
