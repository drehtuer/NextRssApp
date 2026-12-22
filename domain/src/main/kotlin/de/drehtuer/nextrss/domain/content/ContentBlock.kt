package de.drehtuer.nextrss.domain.content

/**
 * One block of an entry's content, in reading order. The entry view renders a list of these natively (design.md §8);
 * the comic view of a later phase consumes the same [Image] blocks.
 */
sealed interface ContentBlock {
    data class Paragraph(val text: RichText) : ContentBlock

    /** A heading of [level] 1 to 6, as h1 to h6. */
    data class Heading(val level: Int, val text: RichText) : ContentBlock

    /** A list item at nesting [depth] (0 for a top-level list); [number] is set for ordered lists, null for bullets. */
    data class ListItem(val text: RichText, val depth: Int, val number: Int?) : ContentBlock

    data class Quote(val blocks: List<ContentBlock>) : ContentBlock

    /**
     * An image to load over HTTPS from [url]. [alt] and [title] are kept for the alt-text option of a later phase.
     * [link] is the target of the link the image is wrapped in, if any, often the full-size copy of the image.
     */
    data class Image(val url: String, val alt: String?, val title: String?, val link: String? = null) : ContentBlock

    // A plain object: there is only one, so the generated members of a data object add nothing.
    object Rule : ContentBlock

    /** An attachment that is not shown inline, opened in the browser. */
    data class AttachmentLink(val url: String, val mimeType: String?) : ContentBlock
}

/** Text with styled ranges, independent of Android; the UI turns it into an AnnotatedString. */
data class RichText(val text: String, val spans: List<Span> = emptyList()) {
    /** [style] applies to the characters from [start] (inclusive) to [end] (exclusive). */
    data class Span(val start: Int, val end: Int, val style: Style)

    sealed interface Style {
        data object Bold : Style

        data object Italic : Style

        data object Code : Style

        data class Link(val url: String) : Style
    }
}
