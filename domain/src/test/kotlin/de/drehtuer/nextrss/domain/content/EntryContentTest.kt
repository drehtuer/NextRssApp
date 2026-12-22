package de.drehtuer.nextrss.domain.content

import de.drehtuer.nextrss.domain.content.ContentBlock.AttachmentLink
import de.drehtuer.nextrss.domain.content.ContentBlock.Image
import de.drehtuer.nextrss.domain.content.ContentBlock.Paragraph
import de.drehtuer.nextrss.domain.content.ContentBlock.Quote
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class EntryContentTest {
    private val itemUrl = "https://comic.example.org/episode-42"
    private val content = EntryContent(HtmlContentParser())

    private fun blocks(body: String?, enclosureMime: String? = null, enclosureLink: String? = null) =
        content.blocks(body = body, itemUrl = itemUrl, enclosureMime = enclosureMime, enclosureLink = enclosureLink)

    @Test
    fun `without an enclosure, the blocks are those of the body`() {
        assertEquals(listOf(Paragraph(RichText("text"))), blocks("<p>text</p>"))
    }

    @Test
    fun `a missing body and no enclosure give no blocks`() {
        assertEquals(emptyList(), blocks(null))
    }

    @Test
    fun `an image enclosure not in the body is shown first (entry-view Image enclosure)`() {
        assertEquals(
            listOf(Image("https://comic.example.org/42.png", null, null), Paragraph(RichText("Episode notes"))),
            blocks("<p>Episode notes</p>", "image/png", "https://comic.example.org/42.png"),
        )
    }

    @Test
    fun `an image enclosure also shown in the body is not duplicated`() {
        val body = """<p>notes</p><img src="https://comic.example.org/42.png">"""
        assertEquals(
            listOf(Paragraph(RichText("notes")), Image("https://comic.example.org/42.png", null, null)),
            blocks(body, "image/png", "https://comic.example.org/42.png"),
        )
    }

    @Test
    fun `the duplicate check compares the URLs as they are loaded`() {
        val body = """<img src="/42.png">"""
        assertEquals(
            listOf(Image("https://comic.example.org/42.png", null, null)),
            blocks(body, "image/png", "http://comic.example.org/42.png"),
        )
    }

    @Test
    fun `an image inside a quote counts as shown`() {
        val body = """<blockquote><img src="https://comic.example.org/42.png"></blockquote>"""
        assertEquals(
            listOf(Quote(listOf(Image("https://comic.example.org/42.png", null, null)))),
            blocks(body, "image/png", "https://comic.example.org/42.png"),
        )
    }

    @Test
    fun `an image enclosure that a body image links to counts as shown (a resized copy linking to the original)`() {
        val body = """<a href="https://cdn.example.org/42.png"><img src="https://cdn.example.org/w_1456/42.png"></a>"""
        assertEquals(
            listOf(Image("https://cdn.example.org/w_1456/42.png", null, null, link = "https://cdn.example.org/42.png")),
            blocks(body, "image/jpeg", "https://cdn.example.org/42.png"),
        )
    }

    @Test
    fun `the link of a body image is compared as it would be loaded`() {
        val body = """<a href="http://cdn.example.org/42.png"><img src="https://cdn.example.org/small/42.png"></a>"""
        assertEquals(
            listOf(Image("https://cdn.example.org/small/42.png", null, null, link = "http://cdn.example.org/42.png")),
            blocks(body, "image/png", "https://cdn.example.org/42.png"),
        )
    }

    @Test
    fun `a body image linking elsewhere does not hide the enclosure`() {
        val body = """<a href="/episode-42"><img src="/thumb.png"></a>"""
        assertEquals(
            listOf(
                Image("https://comic.example.org/42.png", null, null),
                Image("https://comic.example.org/thumb.png", null, null, link = "https://comic.example.org/episode-42"),
            ),
            blocks(body, "image/png", "https://comic.example.org/42.png"),
        )
    }

    @Test
    fun `an image enclosure on its own gives an image`() {
        assertEquals(
            listOf(Image("https://comic.example.org/42.png", null, null)),
            blocks(null, "IMAGE/PNG", "https://comic.example.org/42.png"),
        )
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["42.png", "42.JPG", "42.jpeg", "42.gif", "42.webp", "42.avif", "42.png?size=large"])
    fun `without a MIME type, an image file name makes it an image`(name: String) {
        assertEquals(
            listOf(Image("https://comic.example.org/$name", null, null)),
            blocks(null, null, "https://comic.example.org/$name"),
        )
    }

    @Test
    fun `an audio enclosure is a link after the content (entry-view Audio enclosure)`() {
        assertEquals(
            listOf(Paragraph(RichText("Show notes")), AttachmentLink("https://cast.example.org/42.mp3", "audio/mpeg")),
            blocks("<p>Show notes</p>", "audio/mpeg", "https://cast.example.org/42.mp3"),
        )
    }

    @Test
    fun `an attachment without a MIME type and without an image name is a link`() {
        assertEquals(
            listOf(AttachmentLink("https://cast.example.org/download?id=42", null)),
            blocks(null, " ", "https://cast.example.org/download?id=42"),
        )
    }

    @Test
    fun `a relative enclosure URL is resolved against the entry URL`() {
        assertEquals(
            listOf(AttachmentLink("https://comic.example.org/files/42.pdf", "application/pdf")),
            blocks(null, "application/pdf", "/files/42.pdf"),
        )
    }

    @Test
    fun `an unusable enclosure URL is ignored`() {
        assertEquals(emptyList(), blocks(null, "image/png", "javascript:alert(1)"))
        assertEquals(emptyList(), blocks(null, "audio/mpeg", "javascript:alert(1)"))
        assertEquals(emptyList(), blocks(null, "image/png", " "))
    }
}
