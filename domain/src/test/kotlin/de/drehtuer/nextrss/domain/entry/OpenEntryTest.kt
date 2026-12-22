package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.EntryContent
import de.drehtuer.nextrss.domain.content.HtmlContentParser
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class OpenEntryTest {
    private val store = FakeLocalStore()
    private var marked = 0
    private val openEntry = OpenEntry(
        store,
        EntryContent(HtmlContentParser()),
        MarkRead(store, now = { Instant.ofEpochSecond(7_000) }, onChanged = { marked++ }),
    )

    @Test
    fun `an opened entry has its header data and content blocks (entry-view Entry header, Native content rendering)`() =
        runTest {
            val stored =
                item(
                    10,
                    1,
                    title = "Episode 42",
                    author = "Jane",
                    body = "<p>Hello</p>",
                    enclosureMime = "audio/mpeg",
                    enclosureLink = "https://feed1.example.org/42.mp3",
                )
            store.apply(SyncPlan(listOf(feed(1, "Example Comic")), itemsToUpsert = listOf(stored)))

            val opened = openEntry(10)

            assertEquals(Entry(stored, "Example Comic"), opened?.entry)
            assertEquals(
                listOf(
                    ContentBlock.Paragraph(RichText("Hello")),
                    ContentBlock.AttachmentLink("https://feed1.example.org/42.mp3", "audio/mpeg"),
                ),
                opened?.blocks,
            )
        }

    @Test
    fun `opening an entry marks it read and it stays open (entry-view Mark read on open)`() = runTest {
        store.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1), item(11, 1))))

        val opened = openEntry(10)

        assertEquals(10L, opened?.entry?.item?.id)
        assertEquals(listOf(11L), store.entries(EntryList()).first().map { it.itemId })
        assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 7_000)), store.all())
        assertEquals(1, marked)
    }

    @Test
    fun `an entry that is not stored any more cannot be opened (home-widget Entry no longer available)`() = runTest {
        assertNull(openEntry(10))
        assertEquals(0, marked)
    }

    @Test
    fun `an entry without body still opens`() = runTest {
        store.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1, body = null))))
        assertEquals(emptyList(), openEntry(10)?.blocks)
    }
}
