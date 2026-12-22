package de.drehtuer.nextrss.domain.entry

import java.time.Instant

/**
 * Marks an entry read on the device (entry-view "Mark read on open"): it leaves the unread lists at once and the change
 * is queued for the server. [onChanged] then starts the prompt delivery and updates the widgets.
 */
class MarkRead(
    private val store: EntryStore,
    private val now: () -> Instant,
    private val onChanged: suspend () -> Unit,
) {
    /** Returns false, and runs nothing, if the entry is not stored or is already read. */
    suspend operator fun invoke(itemId: Long): Boolean =
        changed(store.setRead(itemId, read = true, now().epochSecond), onChanged)
}

/** Marks an entry unread on the device (entry-view "Mark unread"), like [MarkRead]. */
class MarkUnread(
    private val store: EntryStore,
    private val now: () -> Instant,
    private val onChanged: suspend () -> Unit,
) {
    /** Returns false, and runs nothing, if the entry is not stored or is already unread. */
    suspend operator fun invoke(itemId: Long): Boolean =
        changed(store.setRead(itemId, read = false, now().epochSecond), onChanged)
}

/** Stars or unstars an entry on the device (entry-view "Star and unstar"), like [MarkRead]. */
class SetStarred(
    private val store: EntryStore,
    private val now: () -> Instant,
    private val onChanged: suspend () -> Unit,
) {
    /** Returns false, and runs nothing, if the entry is not stored or already has this star. */
    suspend operator fun invoke(itemId: Long, starred: Boolean): Boolean =
        changed(store.setStarred(itemId, starred, now().epochSecond), onChanged)
}

private suspend fun changed(changed: Boolean, onChanged: suspend () -> Unit): Boolean {
    if (changed) onChanged()
    return changed
}
