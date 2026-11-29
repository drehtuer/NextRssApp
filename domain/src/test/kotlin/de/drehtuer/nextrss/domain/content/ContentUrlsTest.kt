package de.drehtuer.nextrss.domain.content

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ContentUrlsTest {
    private val base = "https://comic.example.org/2026/11/29/episode-42"

    @Nested
    inner class Images {
        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource(
            "https://cdn.example.org/42.png,      https://cdn.example.org/42.png",
            "http://example.org/comic.png,        https://example.org/comic.png",
            "HTTP://example.org/comic.png,        https://example.org/comic.png",
            "/strips/42.png,                      https://comic.example.org/strips/42.png",
            "42.png,                              https://comic.example.org/2026/11/29/42.png",
            "../28/41.png,                        https://comic.example.org/2026/11/28/41.png",
            "//cdn.example.org/42.png,            https://cdn.example.org/42.png",
            "'  https://cdn.example.org/42.png ', https://cdn.example.org/42.png",
            "https://cdn.example.org/my comic.png, https://cdn.example.org/my%20comic.png",
            "https://cdn.example.org/42.png?w=800#x, https://cdn.example.org/42.png?w=800#x",
        )
        fun `image URLs are resolved and always HTTPS`(raw: String, expected: String) {
            assertEquals(expected, ContentUrls.image(raw, base))
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
            strings = [
                "", "   ", "data:image/png;base64,AAAA", "javascript:alert(1)", "ftp://example.org/42.png",
                "file:///etc/passwd", "https://", "http://[broken", "mailto:artist@example.org", "http:no-host",
            ],
        )
        fun `unusable image URLs are rejected`(raw: String) {
            assertNull(ContentUrls.image(raw, base))
        }

        @Test
        fun `a missing image URL is rejected`() {
            assertNull(ContentUrls.image(null, base))
        }

        @Test
        fun `a relative image URL without a base URL is rejected`() {
            assertNull(ContentUrls.image("42.png", null))
        }

        @Test
        fun `a protocol-relative image URL without a base URL becomes HTTPS`() {
            assertEquals("https://cdn.example.org/42.png", ContentUrls.image("//cdn.example.org/42.png", null))
        }

        @Test
        fun `a protocol-relative image URL on a plain HTTP page still becomes HTTPS`() {
            assertEquals("https://cdn.example.org/42.png", ContentUrls.image("//cdn.example.org/42.png", "http://comic.example.org/"))
        }

        @Test
        fun `a relative URL against a base without a path is resolved below the root`() {
            assertEquals("https://comic.example.org/42.png", ContentUrls.image("42.png", "https://comic.example.org"))
        }

        @Test
        fun `the query and fragment of a base without a path do not leak into the result`() {
            assertEquals("https://comic.example.org/42.png", ContentUrls.image("42.png", "https://comic.example.org?page=2#top"))
        }

        @Test
        fun `a relative URL against a base that is not hierarchical is rejected`() {
            assertNull(ContentUrls.image("42.png", "urn:isbn:123"))
        }

        @Test
        fun `a relative URL against an unusable base URL is rejected`() {
            assertNull(ContentUrls.image("42.png", "not a url"))
            assertNull(ContentUrls.image("42.png", "http://[broken"))
        }
    }

    @Nested
    inner class Links {
        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource(
            "https://comic.example.org/archive, https://comic.example.org/archive",
            "http://old.example.org/page,       http://old.example.org/page",
            "/archive,                          https://comic.example.org/archive",
            "mailto:artist@example.org,         mailto:artist@example.org",
            "MAILTO:artist@example.org,         MAILTO:artist@example.org",
        )
        fun `links are resolved, and HTTP links stay as they are because they open in the browser`(raw: String, expected: String) {
            assertEquals(expected, ContentUrls.link(raw, base))
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
            strings = ["", "javascript:alert(1)", "data:text/html,x", "ftp://example.org/", "http://", "mailto:", "mailto:%20", "http:no-host"],
        )
        fun `unusable links are rejected`(raw: String) {
            assertNull(ContentUrls.link(raw, base))
        }

        @Test
        fun `a relative link without a base URL is rejected`() {
            assertNull(ContentUrls.link("/archive", null))
        }
    }
}
