package de.drehtuer.nextrss.domain.content

import de.drehtuer.nextrss.domain.content.ContentBlock.AttachmentLink
import de.drehtuer.nextrss.domain.content.ContentBlock.Image
import de.drehtuer.nextrss.domain.content.ContentBlock.Quote

/** The blocks the entry view shows for an entry: its body plus its enclosure (entry-view "Image attachments"). */
class EntryContent(private val parser: HtmlContentParser) {
    /**
     * The parsed [body]. An image enclosure that the body does not already show comes first, as it is usually the
     * entry's main content; any other enclosure is a link after the content. The body shows the enclosure if one of its
     * images is the enclosure or links to it: feeds often show a resized copy that links to the original.
     */
    fun blocks(body: String?, itemUrl: String?, enclosureMime: String?, enclosureLink: String?): List<ContentBlock> {
        val blocks = body?.let { parser.parse(it, itemUrl) }.orEmpty()
        if (enclosureLink.isNullOrBlank()) return blocks
        val mime = enclosureMime?.trim()?.lowercase()?.ifEmpty { null }
        return if (isImage(mime, enclosureLink)) {
            val url = ContentUrls.image(enclosureLink, itemUrl) ?: return blocks
            if (url in shownImages(blocks)) blocks else listOf(Image(url, alt = null, title = null)) + blocks
        } else {
            val url = ContentUrls.link(enclosureLink, itemUrl) ?: return blocks
            blocks + AttachmentLink(url, mime)
        }
    }

    private fun isImage(mime: String?, link: String): Boolean =
        mime?.startsWith("image/") ?: IMAGE_FILE.containsMatchIn(link.substringBefore('?').substringBefore('#'))

    /** The images [blocks] show, as they would be loaded: each image's URL and the image its link points to. */
    private fun shownImages(blocks: List<ContentBlock>): Set<String> = blocks.flatMapTo(mutableSetOf()) { block ->
        when (block) {
            is Image -> listOfNotNull(block.url, ContentUrls.image(block.link, base = null))
            is Quote -> shownImages(block.blocks)
            else -> emptyList()
        }
    }
}

private val IMAGE_FILE = Regex("""\.(png|jpe?g|gif|webp|avif)$""", RegexOption.IGNORE_CASE)
