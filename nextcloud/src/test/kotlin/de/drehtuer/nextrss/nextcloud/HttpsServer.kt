package de.drehtuer.nextrss.nextcloud

import java.net.InetAddress
import java.util.concurrent.TimeUnit
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/** A MockWebServer that speaks HTTPS with a test certificate, and a client of the app's configuration that trusts it. */
class HttpsServer(private val extraClientConfig: OkHttpClient.Builder.() -> Unit = {}) : AutoCloseable {
    private val certificate = HeldCertificate.Builder()
        .addSubjectAlternativeName("localhost")
        .addSubjectAlternativeName(InetAddress.getByName("localhost").canonicalHostName)
        .build()

    val server = MockWebServer().apply {
        useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        start()
    }

    private val trusting = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()

    val client: OkHttpClient = NextcloudHttp.client {
        sslSocketFactory(trusting.sslSocketFactory(), trusting.trustManager)
        extraClientConfig()
    }

    /** The server's base URL without a trailing slash, like a normalized server URL. */
    val url: String get() = server.url("/").toString().trimEnd('/')

    fun enqueue(code: Int = 200, body: String = "", vararg headers: Pair<String, String>) {
        val response = MockResponse.Builder().code(code).body(body)
        headers.forEach { (name, value) -> response.addHeader(name, value) }
        server.enqueue(response.build())
    }

    fun enqueue(response: MockResponse) = server.enqueue(response)

    fun takeRequest(): RecordedRequest = checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request arrived" }

    override fun close() = server.close()
}
