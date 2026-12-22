package de.drehtuer.nextrss.domain.entry

/** Builders for folders, feeds and items in tests; every value not given is a plausible default. */
object TestData {
    fun folder(id: Long, name: String = "Folder $id") = Folder(id, name)

    fun feed(id: Long, title: String = "Feed $id", folderId: Long? = null) =
        Feed(id, title, "https://feed$id.example.org/rss", faviconLink = null, folderId = folderId)

    fun item(
        id: Long,
        feedId: Long,
        pubDate: Long = 1_764_000_000L + id,
        title: String? = "Item $id",
        body: String? = "<p>Body of item $id</p>",
        url: String? = "https://feed$feedId.example.org/item/$id",
        author: String? = null,
        enclosureMime: String? = null,
        enclosureLink: String? = null,
        unread: Boolean = true,
        starred: Boolean = false,
    ) = Item(id, feedId, title, author, url, pubDate, body, enclosureMime, enclosureLink, unread, starred)
}
