package de.drehtuer.nextrss.domain.entry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which entries of a source a list shows (entry-filters "State filters"). */
enum class StateFilter {
    /** The unread entries; the default. */
    UNREAD,

    /** The read entries kept on the device. */
    READ,

    /** The starred entries, read or unread. */
    STARRED,
}

/** Which feeds a list shows entries of (entry-filters "Sources"). */
@Serializable
sealed interface EntrySource {
    /** All feeds; the default. */
    @Serializable
    @SerialName("all")
    data object All : EntrySource

    /** The feeds whose folder is [folderId]. */
    @Serializable
    @SerialName("folder")
    data class Folder(val folderId: Long) : EntrySource

    @Serializable
    @SerialName("feed")
    data class Feed(val feedId: Long) : EntrySource
}

/** The name of a list's source, as the top bar, the drawer and the widget header show it. */
sealed interface ListTitle {
    /** The app's own name for all feeds, which the UI translates. */
    data object AllFeeds : ListTitle

    /** A folder name or a feed title, as Nextcloud has it. */
    data class Named(val name: String) : ListTitle
}

/**
 * A list of entries: a [state] filter combined with a [source] (design.md §1). The in-app list, the entry pager and
 * every widget use it, so two lists show the same entries exactly when they are equal. It is stored and passed as JSON:
 * `{"state":"STARRED","source":{"type":"feed","feedId":3}}`.
 */
@Serializable
data class EntryList(val state: StateFilter = StateFilter.UNREAD, val source: EntrySource = EntrySource.All) {
    /** Whether [item], of [feed], belongs to this list. The Room query has the same rules. */
    fun matches(item: Item, feed: Feed): Boolean {
        require(item.feedId == feed.id) { "item ${item.id} is not of feed ${feed.id}" }
        val stateMatches = when (state) {
            StateFilter.UNREAD -> item.unread
            StateFilter.READ -> !item.unread
            StateFilter.STARRED -> item.starred
        }
        val sourceMatches = when (source) {
            EntrySource.All -> true
            is EntrySource.Folder -> feed.folderId == source.folderId
            is EntrySource.Feed -> feed.id == source.feedId
        }
        return stateMatches && sourceMatches
    }

    /**
     * This list, or all feeds with the same state filter if its folder or feed is not among [folders] and [feeds]
     * (entry-filters "Source that disappeared").
     */
    fun resolve(folders: Collection<Folder>, feeds: Collection<Feed>): EntryList {
        val exists = when (source) {
            EntrySource.All -> true
            is EntrySource.Folder -> folders.any { it.id == source.folderId }
            is EntrySource.Feed -> feeds.any { it.id == source.feedId }
        }
        return if (exists) this else copy(source = EntrySource.All)
    }

    /** The name of the source (entry-list "List title"); an unknown source is named like the list it resolves to. */
    fun title(folders: Collection<Folder>, feeds: Collection<Feed>): ListTitle = when (source) {
        EntrySource.All -> null
        is EntrySource.Folder -> folders.firstOrNull { it.id == source.folderId }?.name
        is EntrySource.Feed -> feeds.firstOrNull { it.id == source.feedId }?.title
    }?.let(ListTitle::Named) ?: ListTitle.AllFeeds

    companion object {
        /** All unread entries: the list the app starts with and a widget shows until it is configured. */
        val DEFAULT = EntryList()
    }
}
