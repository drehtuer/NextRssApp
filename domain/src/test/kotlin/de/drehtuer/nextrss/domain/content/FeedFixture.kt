package de.drehtuer.nextrss.domain.content

/**
 * An item exported from the user's Nextcloud News instance: its body as the server sent it, and the fields of the
 * item that [EntryContent] takes. The files are in `src/test/resources/fixtures/`; their format is described in
 * `doc/parser-fixtures.adoc`.
 */
data class FeedFixture(
    val name: String,
    val body: String,
    val url: String?,
    val enclosureMime: String?,
    val enclosureLink: String?,
) {
    /** The blocks the entry view shows for this item. */
    fun blocks(): List<ContentBlock> = EntryContent(HtmlContentParser()).blocks(body, url, enclosureMime, enclosureLink)

    companion object {
        private const val DIRECTORY = "/fixtures"

        /** The fixture [name], from `<name>.html` and `<name>.properties`. */
        fun load(name: String): FeedFixture {
            val properties = java.util.Properties()
            resource("$name.properties").openStream().reader(Charsets.UTF_8).use { properties.load(it) }
            return FeedFixture(
                name = name,
                body = resource("$name.html").readText(Charsets.UTF_8),
                url = properties.getProperty("url"),
                enclosureMime = properties.getProperty("enclosureMime"),
                enclosureLink = properties.getProperty("enclosureLink"),
            )
        }

        /** The names of all fixtures, sorted. */
        fun names(): List<String> {
            val directory = java.io.File(checkNotNull(FeedFixture::class.java.getResource(DIRECTORY)).toURI())
            return directory.list().orEmpty().filter { it.endsWith(".html") }.map { it.removeSuffix(".html") }.sorted()
        }

        private fun resource(file: String) =
            checkNotNull(FeedFixture::class.java.getResource("$DIRECTORY/$file")) { "missing fixture file $file" }
    }
}
