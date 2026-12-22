package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.EntryContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** An entry as a page of the entry view shows it: the header and state come from [entry], the content from [blocks]. */
data class OpenedEntry(val entry: Entry, val blocks: List<ContentBlock>)

/**
 * Loads one page of the entry view: the entry and its body and enclosure as blocks. Marking it read is the pager
 * session's decision ([EntryPagerSession.onSettled]), not this one's.
 */
class LoadEntry(private val store: EntryStore, private val content: EntryContent) {
    /**
     * The entry, then again whenever it changes, for example when it is starred or marked unread. The blocks are only
     * parsed again when the content changed. Null if the entry is not stored, for example because a sync removed it
     * after the widget was drawn; once shown, an entry that a sync removes stays readable with its last state.
     */
    operator fun invoke(itemId: Long): Flow<OpenedEntry?> = flow {
        var shown: OpenedEntry? = null
        store.entry(itemId).collect { entry ->
            val last = shown
            when {
                entry != null -> {
                    val unchanged = last?.takeIf { it.entry.item.sameContent(entry.item) }?.blocks
                    shown = OpenedEntry(entry, unchanged ?: blocks(entry)).also { emit(it) }
                }
                last == null -> emit(null)
            }
        }
    }.distinctUntilChanged()

    private fun blocks(entry: Entry): List<ContentBlock> =
        entry.item.let { content.blocks(it.body, it.url, it.enclosureMime, it.enclosureLink) }

    private fun Item.sameContent(other: Item) = body == other.body &&
        url == other.url &&
        enclosureMime == other.enclosureMime &&
        enclosureLink == other.enclosureLink
}
