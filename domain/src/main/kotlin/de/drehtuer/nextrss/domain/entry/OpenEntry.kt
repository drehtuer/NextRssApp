package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.EntryContent
import kotlinx.coroutines.flow.first

/** An entry as the entry view shows it: the header comes from [entry], the content from [blocks]. */
data class OpenedEntry(val entry: Entry, val blocks: List<ContentBlock>)

/**
 * Opens an entry in the entry view: loads it, turns its body and enclosure into blocks and marks it read (entry-view
 * "Mark read on open"). The returned entry stays readable although it has left the unread entries.
 */
class OpenEntry(private val store: EntryStore, private val content: EntryContent, private val markRead: MarkRead) {
    /** Null if the entry is not stored, e.g. because a sync removed it after the widget was drawn. */
    suspend operator fun invoke(itemId: Long): OpenedEntry? {
        val entry = store.entry(itemId).first() ?: return null
        val item = entry.item
        val blocks = content.blocks(item.body, item.url, item.enclosureMime, item.enclosureLink)
        markRead(itemId)
        return OpenedEntry(entry, blocks)
    }
}
