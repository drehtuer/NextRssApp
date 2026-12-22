package de.drehtuer.nextrss.domain.account

import kotlin.test.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ServerUrlTest {
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        // nextcloud-auth "HTTPS URL accepted"
        "https://cloud.example.org,               https://cloud.example.org",
        // nextcloud-auth "Missing scheme"
        "cloud.example.org,                       https://cloud.example.org",
        "'  cloud.example.org  ',                 https://cloud.example.org",
        "https://cloud.example.org/,              https://cloud.example.org",
        "HTTPS://Cloud.Example.ORG,               https://cloud.example.org",
        "https://example.org/nextcloud/,          https://example.org/nextcloud",
        "https://cloud.example.org:8443,          https://cloud.example.org:8443",
        "cloud.example.org:8443/nextcloud,        https://cloud.example.org:8443/nextcloud",
        "https://192.168.1.10,                    https://192.168.1.10",
    )
    fun `HTTPS URLs and URLs without a scheme are accepted and normalized`(input: String, expected: String) {
        assertEquals(ServerUrl.Valid(expected), ServerUrl.parse(input))
    }

    // nextcloud-auth "Plain HTTP rejected"
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["http://cloud.example.org", "HTTP://cloud.example.org", "ftp://cloud.example.org", "webdav://x.org"])
    fun `other schemes are rejected as not HTTPS`(input: String) {
        assertEquals(ServerUrl.Invalid(ServerUrl.Problem.NOT_HTTPS), ServerUrl.parse(input))
    }

    @ParameterizedTest(name = "''{0}''")
    @ValueSource(strings = ["", "   "])
    fun `an empty URL is rejected`(input: String) {
        assertEquals(ServerUrl.Invalid(ServerUrl.Problem.EMPTY), ServerUrl.parse(input))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "https://", "https:///path", "cloud example.org", "https://cloud.example.org/?a=1",
            "https://cloud.example.org/#top", "https://user@cloud.example.org", "https://[broken",
            "https://cloud.example.org:notaport",
        ],
    )
    fun `malformed URLs are rejected`(input: String) {
        assertEquals(ServerUrl.Invalid(ServerUrl.Problem.MALFORMED), ServerUrl.parse(input))
    }

    // nextcloud-auth "Pasted HTTPS URL": the field shows https:// before the address, so a pasted one is dropped.
    @ParameterizedTest(name = "''{0}'' -> ''{1}''")
    @CsvSource(
        "https://cloud.example.org,               cloud.example.org",
        "HTTPS://Cloud.Example.org/nextcloud,     Cloud.Example.org/nextcloud",
        "'  https://cloud.example.org',           cloud.example.org",
        "https://,                                ''",
        "https://https://cloud.example.org,       https://cloud.example.org",
    )
    fun `the address field drops a leading https because it shows one`(input: String, expected: String) {
        assertEquals(expected, ServerUrl.fieldText(input))
    }

    @ParameterizedTest(name = "''{0}''")
    @ValueSource(
        strings = [
            "", "cloud.example.org", " cloud.example.org", "https:/", "http://cloud.example.org",
            "ftp://cloud.example.org", "cloud.example.org/https://",
        ],
    )
    fun `the address field keeps everything else, so that other schemes are still rejected`(input: String) {
        assertEquals(input, ServerUrl.fieldText(input))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "https://cloud.example.org", "HTTPS://cloud.example.org:8443/nc", "http://cloud.example.org",
            "cloud.example.org",
        ],
    )
    fun `the field text parses like what was entered`(input: String) {
        assertEquals(ServerUrl.parse(input), ServerUrl.parse(ServerUrl.fieldText(input)))
    }
}
