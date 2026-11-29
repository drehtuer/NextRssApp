package de.drehtuer.nextrss.domain.content

import java.net.URI
import java.net.URISyntaxException

/** How URLs found in an entry's content are resolved and which ones the app accepts (entry-view spec). */
object ContentUrls {
    private val WEB_SCHEMES = setOf("http", "https")

    /**
     * The URL to load an image from: [raw] resolved against [base], always HTTPS (`http://` is rewritten), or null if it
     * is not a web URL. Content is never loaded over plain HTTP.
     */
    fun image(raw: String?, base: String?): String? {
        val uri = resolve(raw, base) ?: return null
        val scheme = uri.scheme.lowercase()
        if (scheme !in WEB_SCHEMES || uri.host == null) return null
        return "https" + uri.toString().substring(uri.scheme.length)
    }

    /**
     * The target of a link: [raw] resolved against [base], or null unless it is a web or mail address. Links open in the
     * browser, so plain HTTP links are kept as they are.
     */
    fun link(raw: String?, base: String?): String? {
        val uri = resolve(raw, base) ?: return null
        return when (uri.scheme.lowercase()) {
            in WEB_SCHEMES -> uri.takeIf { it.host != null }?.toString()
            "mailto" -> uri.takeIf { it.schemeSpecificPart.isNotBlank() }?.toString()
            else -> null
        }
    }

    /** [raw] as an absolute URI, resolved against [base] if relative; protocol-relative URLs default to HTTPS. */
    private fun resolve(raw: String?, base: String?): URI? {
        val reference = raw?.let(::parse) ?: return null
        if (reference.isAbsolute) return reference
        val baseUri = base?.let(::parse)?.takeIf { it.isAbsolute }
        val resolved = when {
            baseUri != null -> withRootPath(baseUri).resolve(reference)
            reference.host != null -> URI("https:$reference")
            else -> return null
        }
        return resolved.takeIf { it.isAbsolute }
    }

    private fun parse(text: String): URI? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return try {
            URI(trimmed.replace(" ", "%20"))
        } catch (_: URISyntaxException) {
            null
        }
    }

    /** java.net.URI resolves "a.png" against "https://host" to "https://hosta.png"; a root path avoids that. */
    private fun withRootPath(uri: URI): URI {
        // A URI with a host is hierarchical, so its raw path is never null.
        if (uri.host == null || uri.rawPath.isNotEmpty()) return uri
        // Built as a string: the multi-argument URI constructors would encode the '%' of escapes a second time.
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
        return URI("${uri.scheme}://${uri.rawAuthority}/$query$fragment")
    }
}
