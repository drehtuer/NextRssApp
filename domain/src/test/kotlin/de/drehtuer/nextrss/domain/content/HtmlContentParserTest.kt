package de.drehtuer.nextrss.domain.content

import de.drehtuer.nextrss.domain.content.ContentBlock.Heading
import de.drehtuer.nextrss.domain.content.ContentBlock.Image
import de.drehtuer.nextrss.domain.content.ContentBlock.ListItem
import de.drehtuer.nextrss.domain.content.ContentBlock.Paragraph
import de.drehtuer.nextrss.domain.content.ContentBlock.Quote
import de.drehtuer.nextrss.domain.content.ContentBlock.Rule
import de.drehtuer.nextrss.domain.content.RichText.Span
import de.drehtuer.nextrss.domain.content.RichText.Style
import kotlin.test.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class HtmlContentParserTest {
    private val parser = HtmlContentParser()

    private fun parse(html: String, baseUrl: String? = "https://comic.example.org/2026/11/29/episode-42") =
        parser.parse(html, baseUrl)

    private fun paragraph(text: String, vararg spans: Span) = Paragraph(RichText(text, spans.toList()))

    @Nested
    inner class Paragraphs {
        @Test
        fun `empty and blank bodies give no blocks`() {
            assertEquals(emptyList(), parse(""))
            assertEquals(emptyList(), parse("  \n\t "))
            assertEquals(emptyList(), parse("<p> </p><div>\n</div>"))
        }

        @Test
        fun `plain text becomes one paragraph`() {
            assertEquals(listOf(paragraph("Hello world")), parse("Hello world"))
        }

        @Test
        fun `each p and div is its own paragraph`() {
            assertEquals(
                listOf(paragraph("First"), paragraph("Second"), paragraph("Third")),
                parse("<p>First</p><p>Second</p><div>Third</div>"),
            )
        }

        @Test
        fun `whitespace is collapsed and trimmed like in a browser`() {
            assertEquals(listOf(paragraph("one two three")), parse("<p>\n  one   two\n\tthree  </p>"))
        }

        @Test
        fun `text around a block element becomes separate paragraphs`() {
            assertEquals(
                listOf(paragraph("before"), paragraph("inside"), paragraph("after")),
                parse("before<div>inside</div>after"),
            )
        }

        @Test
        fun `br is a line break inside the paragraph`() {
            assertEquals(listOf(paragraph("line one\nline two")), parse("<p>line one <br> line two</p>"))
        }

        @Test
        fun `br at the start or end of a paragraph is dropped`() {
            assertEquals(listOf(paragraph("text")), parse("<p><br>text<br></p>"))
        }

        @Test
        fun `HTML entities are decoded`() {
            assertEquals(listOf(paragraph("Tom & Jerry <3")), parse("<p>Tom &amp; Jerry &lt;3</p>"))
        }

        @Test
        fun `pre keeps its whitespace and line breaks`() {
            assertEquals(listOf(paragraph("a  b\n  c")), parse("<pre>\na  b\n  c\n</pre>"))
        }

        @Test
        fun `pre keeps whitespace across nested elements`() {
            assertEquals(listOf(paragraph("a  b\n c", Span(3, 4, Style.Bold))), parse("<pre>a  <b>b</b>\n c</pre>"))
        }

        @Test
        fun `comments are ignored`() {
            assertEquals(listOf(paragraph("a b")), parse("<p>a <!-- note --> b</p>"))
        }

        @Test
        fun `table cells are separated by spaces and rows become paragraphs`() {
            assertEquals(
                listOf(paragraph("A B"), paragraph("C D")),
                parse("<table><tr><th>A</th><th>B</th></tr><tr><td>C</td><td>D</td></tr></table>"),
            )
        }
    }

    @Nested
    inner class InlineFormatting {
        @Test
        fun `bold and strong`() {
            assertEquals(
                listOf(paragraph("a bold b strong", Span(2, 6, Style.Bold), Span(9, 15, Style.Bold))),
                parse("<p>a <b>bold</b> b <strong>strong</strong></p>"),
            )
        }

        @Test
        fun `italic, em and cite`() {
            assertEquals(
                listOf(
                    paragraph(
                        "i e c",
                        Span(0, 1, Style.Italic),
                        Span(2, 3, Style.Italic),
                        Span(4, 5, Style.Italic),
                    ),
                ),
                parse("<p><i>i</i> <em>e</em> <cite>c</cite></p>"),
            )
        }

        @Test
        fun `code, kbd and samp`() {
            assertEquals(
                listOf(
                    paragraph(
                        "x y z",
                        Span(0, 1, Style.Code),
                        Span(2, 3, Style.Code),
                        Span(4, 5, Style.Code),
                    ),
                ),
                parse("<p><code>x</code> <kbd>y</kbd> <samp>z</samp></p>"),
            )
        }

        @Test
        fun `nested styles produce overlapping spans, inner first`() {
            assertEquals(
                listOf(paragraph("bold italic", Span(5, 11, Style.Italic), Span(0, 11, Style.Bold))),
                parse("<p><b>bold <i>italic</i></b></p>"),
            )
        }

        @Test
        fun `empty styled elements produce no span`() {
            assertEquals(listOf(paragraph("text")), parse("<p><b></b>text<i> </i></p>"))
        }

        @Test
        fun `unknown inline elements keep their text`() {
            assertEquals(listOf(paragraph("a b c")), parse("<p><span>a</span> <font>b</font> <x-custom>c</x-custom></p>"))
        }

        @Test
        fun `a span that ends in trailing whitespace is clamped to the trimmed text`() {
            assertEquals(listOf(paragraph("bold", Span(0, 4, Style.Bold))), parse("<p><b>bold </b></p>"))
        }

        @Test
        fun `a style spanning a block boundary continues in the next paragraph`() {
            assertEquals(
                listOf(paragraph("one", Span(0, 3, Style.Bold)), paragraph("two", Span(0, 3, Style.Bold))),
                parse("<b>one<p>two</p></b>"),
            )
        }
    }

    @Nested
    inner class Links {
        @Test
        fun `a link becomes a link span over its text`() {
            assertEquals(
                listOf(paragraph("see archive", Span(4, 11, Style.Link("https://comic.example.org/archive")))),
                parse("""<p>see <a href="https://comic.example.org/archive">archive</a></p>"""),
            )
        }

        @Test
        fun `a link without a usable target keeps its text without a span`() {
            assertEquals(
                listOf(paragraph("a b c")),
                parse("""<p><a>a</a> <a href="javascript:alert(1)">b</a> <a href="">c</a></p>"""),
            )
        }

        @Test
        fun `mailto links are kept`() {
            assertEquals(
                listOf(paragraph("mail", Span(0, 4, Style.Link("mailto:artist@example.org")))),
                parse("""<a href="mailto:artist@example.org">mail</a>"""),
            )
        }
    }

    @Nested
    inner class Headings {
        @Test
        fun `h1 to h6 become headings with their level`() {
            val html = (1..6).joinToString("") { "<h$it>Title $it</h$it>" }
            assertEquals((1..6).map { Heading(it, RichText("Title $it")) }, parse(html))
        }

        @Test
        fun `a heading keeps inline formatting`() {
            assertEquals(
                listOf(Heading(2, RichText("A big one", listOf(Span(2, 5, Style.Bold))))),
                parse("<h2>A <b>big</b> one</h2>"),
            )
        }

        @Test
        fun `an empty heading gives no block`() {
            assertEquals(emptyList(), parse("<h3> </h3>"))
        }
    }

    @Nested
    inner class Lists {
        @Test
        fun `unordered list items are bullets at depth 0`() {
            assertEquals(
                listOf(ListItem(RichText("one"), depth = 0, number = null), ListItem(RichText("two"), 0, null)),
                parse("<ul><li>one</li><li>two</li></ul>"),
            )
        }

        @Test
        fun `ordered list items are numbered from 1`() {
            assertEquals(
                listOf(ListItem(RichText("a"), 0, 1), ListItem(RichText("b"), 0, 2)),
                parse("<ol><li>a</li><li>b</li></ol>"),
            )
        }

        @Test
        fun `ordered list honours the start attribute`() {
            assertEquals(
                listOf(ListItem(RichText("five"), 0, 5), ListItem(RichText("six"), 0, 6)),
                parse("""<ol start="5"><li>five</li><li>six</li></ol>"""),
            )
        }

        @Test
        fun `an invalid start attribute falls back to 1`() {
            assertEquals(listOf(ListItem(RichText("a"), 0, 1)), parse("""<ol start="x"><li>a</li></ol>"""))
        }

        @Test
        fun `nested lists increase the depth`() {
            assertEquals(
                listOf(
                    ListItem(RichText("outer"), 0, null),
                    ListItem(RichText("inner 1"), 1, 1),
                    ListItem(RichText("inner 2"), 1, 2),
                    ListItem(RichText("next"), 0, null),
                ),
                parse("<ul><li>outer<ol><li>inner 1</li><li>inner 2</li></ol></li><li>next</li></ul>"),
            )
        }

        @Test
        fun `text directly inside a list but outside items becomes a paragraph`() {
            assertEquals(listOf(paragraph("stray"), ListItem(RichText("item"), 0, null)), parse("<ul>stray<li>item</li></ul>"))
        }

        @Test
        fun `other elements directly inside a list are kept as blocks`() {
            assertEquals(
                listOf(paragraph("loose"), ListItem(RichText("item"), 0, null)),
                parse("<ul><div>loose</div><li>item</li></ul>"),
            )
        }

        @Test
        fun `empty list items are skipped but still counted`() {
            assertEquals(listOf(ListItem(RichText("b"), 0, 2)), parse("<ol><li></li><li>b</li></ol>"))
        }
    }

    @Nested
    inner class Quotes {
        @Test
        fun `blockquote wraps its blocks`() {
            assertEquals(
                listOf(Quote(listOf(paragraph("quoted"), paragraph("more")))),
                parse("<blockquote><p>quoted</p><p>more</p></blockquote>"),
            )
        }

        @Test
        fun `nested blockquotes nest`() {
            assertEquals(
                listOf(Quote(listOf(paragraph("outer"), Quote(listOf(paragraph("inner")))))),
                parse("<blockquote>outer<blockquote>inner</blockquote></blockquote>"),
            )
        }

        @Test
        fun `an empty blockquote gives no block`() {
            assertEquals(emptyList(), parse("<blockquote> </blockquote>"))
        }
    }

    @Nested
    inner class Images {
        @Test
        fun `an image becomes an image block with alt and title`() {
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", alt = "Panel", title = "The joke")),
                parse("""<img src="https://comic.example.org/42.png" alt="Panel" title="The joke">"""),
            )
        }

        @Test
        fun `blank alt and title are absent`() {
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", alt = null, title = null)),
                parse("""<img src="https://comic.example.org/42.png" alt=" " title="">"""),
            )
        }

        @Test
        fun `an image inside a paragraph splits the paragraph at its position`() {
            assertEquals(
                listOf(paragraph("before"), Image("https://comic.example.org/42.png", null, null), paragraph("after")),
                parse("""<p>before <img src="https://comic.example.org/42.png"> after</p>"""),
            )
        }

        @Test
        fun `an image inside a link is shown as an image that keeps the link's target`() {
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", null, null, link = "https://comic.example.org/42")),
                parse("""<a href="https://comic.example.org/42"><img src="https://comic.example.org/42.png"></a>"""),
            )
        }

        @Test
        fun `an image without a usable source is dropped`() {
            assertEquals(emptyList(), parse("""<img><img src=""><img src="data:image/png;base64,AAAA">"""))
        }

        @Test
        fun `an image inside picture and figure is found, the caption becomes a paragraph`() {
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", null, null), paragraph("Caption")),
                parse(
                    """<figure><picture><source srcset="https://comic.example.org/42.webp">""" +
                        """<img src="https://comic.example.org/42.png"></picture><figcaption>Caption</figcaption></figure>""",
                ),
            )
        }
    }

    @Nested
    inner class UrlResolution {
        @Test
        fun `an http image URL is requested via https (entry-view HTTPS-only image loading)`() {
            assertEquals(
                listOf(Image("https://example.org/comic.png", null, null)),
                parse("""<img src="http://example.org/comic.png">"""),
            )
        }

        @Test
        fun `relative image and link URLs are resolved against the entry URL`() {
            assertEquals(
                listOf(
                    Image("https://comic.example.org/strips/42.png", null, null),
                    paragraph("next", Span(0, 4, Style.Link("https://comic.example.org/2026/11/29/episode-43"))),
                ),
                parse("""<img src="/strips/42.png"><a href="episode-43">next</a>"""),
            )
        }

        @Test
        fun `without an entry URL, relative URLs are dropped`() {
            assertEquals(listOf(paragraph("next")), parse("""<img src="/strips/42.png"><a href="episode-43">next</a>""", null))
        }
    }

    @Nested
    inner class Rules {
        @Test
        fun `hr becomes a rule between paragraphs`() {
            assertEquals(listOf(paragraph("a"), Rule, paragraph("b")), parse("<p>a</p><hr><p>b</p>"))
        }
    }

    @Nested
    inner class DroppedElements {
        @Test
        fun `script and style are neither run nor shown`() {
            assertEquals(
                listOf(paragraph("visible")),
                parse("<script>alert('x')</script><style>p{color:red}</style><p>visible</p>"),
            )
        }

        @Test
        fun `iframes, forms, embedded objects and media are dropped with their content`() {
            val html = """
                <iframe src="https://video.example.org">fallback</iframe>
                <form><input value="x"><button>Send</button><select><option>o</option></select><textarea>t</textarea></form>
                <object>obj</object><embed src="x"><noscript>ns</noscript>
                <video>v</video><audio>a</audio><svg><text>s</text></svg><canvas>c</canvas><template>tpl</template>
                <p>kept</p>
            """.trimIndent()
            assertEquals(listOf(paragraph("kept")), parse(html))
        }

        @Test
        fun `a full HTML document only yields its body`() {
            assertEquals(
                listOf(paragraph("body text")),
                parse("<html><head><title>Title</title><meta charset=utf-8></head><body><p>body text</p></body></html>"),
            )
        }
    }

    @Nested
    inner class ImageLinks {
        @Test
        fun `the link of an image is that of the innermost enclosing link, resolved like any link`() {
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", null, null, "http://comic.example.org/42-full")),
                parse("""<p><a href="http://comic.example.org/42-full"><span><img src="/42.png"></span></a></p>"""),
            )
            assertEquals(
                listOf(Image("https://comic.example.org/42.png", null, null, link = "https://comic.example.org/full")),
                parse("""<a href="/full"><img src="/42.png"></a>"""),
            )
        }

        @Test
        fun `an image outside a link, or in a link without a usable target, has no link`() {
            assertEquals(
                listOf(
                    Image("https://comic.example.org/1.png", null, null),
                    Image("https://comic.example.org/2.png", null, null),
                ),
                parse("""<img src="/1.png"><a href="javascript:void(0)"><img src="/2.png"></a>"""),
            )
        }
    }
}
