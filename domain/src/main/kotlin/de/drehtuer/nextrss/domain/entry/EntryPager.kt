package de.drehtuer.nextrss.domain.entry

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The pages of an entry view: the [itemIds] of the list it was opened from, taken once when it opened, and the page it
 * opened on. The pages stay the same while the entry view is open, even when entries are read or the list changes
 * (entry-view "Swipe between entries").
 */
data class PagerSnapshot(val itemIds: List<Long>, val startPage: Int) {
    init {
        require(itemIds.isNotEmpty()) { "a pager needs at least one entry" }
        require(startPage in itemIds.indices) { "start page $startPage outside ${itemIds.indices}" }
    }
}

/** The pages for opening [itemId] from a list of [listIds]: the list, or the entry alone if it is not in the list. */
fun pagerSnapshot(listIds: List<Long>, itemId: Long): PagerSnapshot {
    val start = listIds.indexOf(itemId)
    return if (start < 0) PagerSnapshot(listOf(itemId), 0) else PagerSnapshot(listIds, start)
}

/**
 * One visit of the entry view (design.md §7): it pages through [snapshot] and decides which entries are marked read.
 * Only the page the pager settles on is marked, never a prefetched neighbour. An entry the user marked unread is in
 * [keptUnread] and is not marked read again until the entry view is left (entry-view "Mark read on open").
 *
 * The ViewModel keeps [snapshot] and [keptUnread] in its `SavedStateHandle` and passes them back after process death.
 * Calls are handled one after another, in the order they are made.
 */
class EntryPagerSession(
    val snapshot: PagerSnapshot,
    private val markRead: MarkRead,
    private val markUnread: MarkUnread,
    keptUnread: Set<Long> = emptySet(),
) {
    private val mutex = Mutex()

    /** The entries the user marked unread during this visit. */
    var keptUnread: Set<Long> = keptUnread
        private set

    val pageCount: Int get() = snapshot.itemIds.size

    /** The entry shown on [page], or null outside the pages: the pager stops at the first and the last entry. */
    fun itemIdAt(page: Int): Long? = snapshot.itemIds.getOrNull(page)

    /** The pager settled on [page]: its entry is marked read unless it is kept unread. Returns whether it changed. */
    suspend fun onSettled(page: Int): Boolean = mutex.withLock {
        val itemId = itemIdAt(page) ?: return@withLock false
        itemId !in keptUnread && markRead(itemId)
    }

    /** [itemId] is marked unread at once and kept unread for this visit. Returns whether it changed. */
    suspend fun onMarkUnread(itemId: Long): Boolean = mutex.withLock {
        keptUnread = keptUnread + itemId
        markUnread(itemId)
    }

    companion object {
        /** Opens [itemId] from [list]: the pages are the list's entries in [store] at this moment. */
        suspend fun open(
            store: EntryStore,
            list: EntryList,
            itemId: Long,
            markRead: MarkRead,
            markUnread: MarkUnread,
        ): EntryPagerSession = EntryPagerSession(pagerSnapshot(store.entryIds(list), itemId), markRead, markUnread)
    }
}
