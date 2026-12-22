package de.drehtuer.nextrss.domain.content

import de.drehtuer.nextrss.domain.content.ContentBlock.Heading
import de.drehtuer.nextrss.domain.content.ContentBlock.Image
import de.drehtuer.nextrss.domain.content.ContentBlock.ListItem
import de.drehtuer.nextrss.domain.content.ContentBlock.Paragraph
import de.drehtuer.nextrss.domain.content.ContentBlock.Quote
import de.drehtuer.nextrss.domain.content.ContentBlock.Rule
import de.drehtuer.nextrss.domain.content.RichText.Style
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Turns an entry's HTML into [ContentBlock]s (entry-view "Native content rendering"). Only known elements are
 * interpreted; scripts, styles, embedded content and forms are dropped with everything inside them, and the text of
 * any other element is kept as plain text.
 */
class HtmlContentParser {
    /** The blocks of [html]; relative URLs are resolved against [baseUrl], the entry's own URL, if there is one. */
    fun parse(html: String, baseUrl: String?): List<ContentBlock> {
        val collector = BlockCollector(baseUrl)
        collector.visitChildren(Jsoup.parseBodyFragment(html).body())
        return collector.finish()
    }
}

private val DROPPED = setOf(
    "script", "style", "iframe", "frame", "frameset", "form", "input", "button", "select", "textarea", "object",
    "embed", "noscript", "video", "audio", "svg", "math", "canvas", "template", "head", "title", "meta", "link",
)

private val BLOCKS = setOf(
    "p", "div", "section", "article", "header", "footer", "main", "aside", "nav", "figure", "figcaption", "table",
    "thead", "tbody", "tfoot", "tr", "caption", "dl", "dt", "dd", "center", "address", "details", "summary",
)

/** The characters HTML collapses; unlike \\s, not the non-breaking space. */
private val HTML_WHITESPACE = Regex("""[ \t\n\r\u000C]+""")

private val HEADINGS = mapOf("h1" to 1, "h2" to 2, "h3" to 3, "h4" to 4, "h5" to 5, "h6" to 6)

private val INLINE_STYLES = mapOf(
    "b" to Style.Bold, "strong" to Style.Bold,
    "i" to Style.Italic, "em" to Style.Italic, "cite" to Style.Italic,
    "code" to Style.Code, "kbd" to Style.Code, "samp" to Style.Code, "tt" to Style.Code,
)

/** What the text collected since the last block boundary becomes when it is flushed. */
private sealed interface PendingKind {
    data object AsParagraph : PendingKind

    data class AsHeading(val level: Int) : PendingKind

    data class AsListItem(val depth: Int, val number: Int?) : PendingKind
}

private class BlockCollector(private val baseUrl: String?) {
    private val blocks = mutableListOf<ContentBlock>()
    private val inline = RichTextBuilder()
    private var kind: PendingKind = PendingKind.AsParagraph
    private var listDepth = 0
    private var preformatted = 0

    fun finish(): List<ContentBlock> {
        flush()
        return blocks.toList()
    }

    fun visitChildren(element: Element) {
        element.childNodes().forEach(::visit)
    }

    private fun visit(node: Node) {
        when (node) {
            is TextNode -> inline.appendText(node.wholeText, preserveWhitespace = preformatted > 0)
            is Element -> visitElement(node)
            // Comments, doctype and data nodes carry nothing to show.
            else -> Unit
        }
    }

    private fun visitElement(element: Element) {
        val tag = element.normalName()
        when {
            tag in DROPPED -> Unit
            tag == "br" -> inline.lineBreak()
            tag == "img" -> image(element)
            tag == "hr" -> block { blocks += Rule }
            tag == "a" -> styled(ContentUrls.link(element.attr("href"), baseUrl)?.let(Style::Link), element)
            tag in INLINE_STYLES -> styled(INLINE_STYLES.getValue(tag), element)
            tag in HEADINGS -> block(PendingKind.AsHeading(HEADINGS.getValue(tag))) { visitChildren(element) }
            tag == "ul" || tag == "ol" -> list(element, ordered = tag == "ol")
            tag == "blockquote" -> quote(element)
            tag == "pre" -> preformatted(element)
            tag in BLOCKS -> block { visitChildren(element) }
            tag == "td" || tag == "th" -> {
                visitChildren(element)
                inline.appendText(" ", preserveWhitespace = false)
            }
            else -> visitChildren(element)
        }
    }

    /** Flushes pending text, runs [content] collecting text as [pendingKind], and flushes again. */
    private inline fun block(pendingKind: PendingKind = PendingKind.AsParagraph, content: () -> Unit) {
        flush()
        kind = pendingKind
        content()
        flush()
    }

    private fun flush() {
        val text = inline.build()
        if (text != null) {
            blocks += when (val pending = kind) {
                PendingKind.AsParagraph -> Paragraph(text)
                is PendingKind.AsHeading -> Heading(pending.level, text)
                is PendingKind.AsListItem -> ListItem(text, pending.depth, pending.number)
            }
        }
        kind = PendingKind.AsParagraph
    }

    private fun styled(style: Style?, element: Element) {
        if (style == null) return visitChildren(element)
        inline.push(style)
        visitChildren(element)
        inline.pop()
    }

    private fun image(element: Element) {
        val url = ContentUrls.image(element.attr("src"), baseUrl) ?: return
        // Searched in the document rather than in the open styles, so that a quote inside the link still finds it.
        val link = element.parents().firstOrNull { it.normalName() == "a" }
            ?.let { ContentUrls.link(it.attr("href"), baseUrl) }
        block {
            blocks += Image(url, element.attr("alt").ifBlank { null }, element.attr("title").ifBlank { null }, link)
        }
    }

    private fun list(element: Element, ordered: Boolean) {
        val start = if (ordered) element.attr("start").toIntOrNull() ?: 1 else null
        val depth = listDepth
        listDepth++
        block {
            var index = 0
            element.childNodes().forEach { child ->
                if (child is Element && child.normalName() == "li") {
                    val number = start?.plus(index)
                    index++
                    block(PendingKind.AsListItem(depth, number)) { visitChildren(child) }
                } else {
                    visit(child)
                }
            }
        }
        listDepth--
    }

    private fun quote(element: Element) {
        flush()
        val nested = BlockCollector(baseUrl)
        nested.visitChildren(element)
        val quoted = nested.finish()
        if (quoted.isNotEmpty()) blocks += Quote(quoted)
    }

    private fun preformatted(element: Element) {
        preformatted++
        block { visitChildren(element) }
        preformatted--
    }
}

/** Collects text with styled ranges, collapsing whitespace the way a browser does. */
private class RichTextBuilder {
    private val text = StringBuilder()
    private val spans = mutableListOf<RichText.Span>()

    /** Styles that are open, with the offset they started at. */
    private val open = ArrayDeque<Pair<Style, Int>>()

    fun push(style: Style) {
        open.addLast(style to text.length)
    }

    fun pop() {
        val (style, start) = open.removeLast()
        if (text.length > start) spans += RichText.Span(start, text.length, style)
    }

    fun appendText(raw: String, preserveWhitespace: Boolean) {
        if (preserveWhitespace) {
            text.append(if (text.isEmpty()) raw.trimStart('\n') else raw)
            return
        }
        val collapsed = raw.replace(HTML_WHITESPACE, " ")
        val atLineStart = text.isEmpty() || text.last() == ' ' || text.last() == '\n'
        text.append(if (atLineStart) collapsed.trimStart() else collapsed)
    }

    fun lineBreak() {
        if (text.isEmpty()) return
        if (text.last() == ' ') text.setLength(text.length - 1)
        text.append('\n')
    }

    /**
     * The text collected so far without trailing whitespace, or null if it is blank; the builder is empty afterwards.
     * Styles that are still open end here and continue in the next text.
     */
    fun build(): RichText? {
        open.forEach { (style, start) -> if (text.length > start) spans += RichText.Span(start, text.length, style) }
        val length = text.trimEnd().length
        val result = if (length == 0) {
            null
        } else {
            RichText(
                text.substring(0, length),
                spans.map { it.copy(end = minOf(it.end, length)) }.filter { it.start < it.end },
            )
        }
        text.setLength(0)
        spans.clear()
        open.replaceAll { (style, _) -> style to 0 }
        return result
    }
}
