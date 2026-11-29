package de.drehtuer.nextrss.domain.entry

import java.time.Instant

/**
 * Marks an entry read on the device (entry-view "Mark read on open"): it leaves the unread lists at once and its
 * read-mark is queued for the server. [onMarked] then starts the delivery and updates the widget.
 */
class MarkRead(private val store: EntryStore, private val now: () -> Instant, private val onMarked: suspend () -> Unit) {
    /** Returns false if the entry was not stored as unread, e.g. because a sync removed it meanwhile. */
    suspend operator fun invoke(itemId: Long): Boolean {
        val marked = store.markRead(itemId, now().epochSecond)
        if (marked) onMarked()
        return marked
    }
}
