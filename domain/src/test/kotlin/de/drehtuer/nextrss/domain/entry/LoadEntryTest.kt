package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.EntryContent
import de.drehtuer.nextrss.domain.content.HtmlContentParser
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** Loading one page of the entry view: the entry, its content blocks and its live state. */
@OptIn(ExperimentalCoroutinesApi::class)
class LoadEntryTest {
    private val store = FakeLocalStore()
    private val loadEntry = LoadEntry(store, EntryContent(HtmlContentParser()))

    private suspend fun stored(vararg items: Item) =
        store.apply(SyncPlan(listOf(feed(1, "Example Comic")), itemsToUpsert = items.toList()))

    @Test
    fun `a loaded entry has its header data and content blocks (entry-view Entry header, Native content rendering)`() =
        runTest {
            val episode = item(
                10,
                1,
                title = "Episode 42",
                author = "Jane",
                body = "<p>Hello</p>",
                enclosureMime = "audio/mpeg",
                enclosureLink = "https://feed1.example.org/42.mp3",
            )
            stored(episode)

            val loaded = loadEntry(10).first()

            assertEquals(Entry(episode, "Example Comic"), loaded?.entry)
            assertEquals(
                listOf(
                    ContentBlock.Paragraph(RichText("Hello")),
                    ContentBlock.AttachmentLink("https://feed1.example.org/42.mp3", "audio/mpeg"),
                ),
                loaded?.blocks,
            )
        }

    @Test
    fun `loading does not mark the entry read, the pager session decides that`() = runTest {
        stored(item(10, 1))
        loadEntry(10).first()
        assertEquals(true, store.entry(10).first()?.item?.unread)
        assertEquals(emptyList<Nothing>(), store.all())
    }

    @Test
    fun `an entry that is not stored loads as null (home-widget Entry no longer available)`() = runTest {
        assertNull(loadEntry(10).first())
    }

    @Test
    fun `an entry without body still loads`() = runTest {
        stored(item(10, 1, body = null))
        assertEquals(emptyList<Nothing>(), loadEntry(10).first()?.blocks)
    }

    @Test
    fun `a change of its state is shown at once, without parsing the content again (entry-view Star an entry)`() =
        runTest {
            stored(item(10, 1))
            val emissions = mutableListOf<OpenedEntry?>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { loadEntry(10).toList(emissions) }

            store.setStarred(10, starred = true, at = 1)
            store.setRead(10, read = true, at = 2)

            assertEquals(listOf(false, true, true), emissions.map { it?.entry?.item?.starred })
            assertEquals(listOf(true, true, false), emissions.map { it?.entry?.item?.unread })
            assertSame(emissions[0]?.blocks, emissions[2]?.blocks)
        }

    @Test
    fun `new content from a sync is parsed again`() = runTest {
        stored(item(10, 1, body = "<p>Old</p>"))
        val emissions = mutableListOf<OpenedEntry?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { loadEntry(10).toList(emissions) }

        stored(item(10, 1, body = "<p>New</p>"))

        assertEquals(
            listOf(listOf(ContentBlock.Paragraph(RichText("Old"))), listOf(ContentBlock.Paragraph(RichText("New")))),
            emissions.map { it?.blocks },
        )
        assertNotSame(emissions[0]?.blocks, emissions[1]?.blocks)
    }

    @ParameterizedTest
    @ValueSource(strings = ["url", "enclosureMime", "enclosureLink"])
    fun `a new link or enclosure is parsed again too`(field: String) = runTest {
        val old = item(10, 1, enclosureMime = "image/png", enclosureLink = "https://feed1.example.org/a.png")
        stored(old)
        val emissions = mutableListOf<OpenedEntry?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { loadEntry(10).toList(emissions) }

        stored(
            when (field) {
                "url" -> old.copy(url = "https://feed1.example.org/moved")
                "enclosureMime" -> old.copy(enclosureMime = "audio/mpeg")
                else -> old.copy(enclosureLink = "https://feed1.example.org/b.png")
            },
        )

        assertEquals(2, emissions.size)
        assertNotSame(emissions[0]?.blocks, emissions[1]?.blocks)
    }

    @Test
    fun `an entry removed by a sync while it is shown stays readable`() = runTest {
        stored(item(10, 1))
        val emissions = mutableListOf<OpenedEntry?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { loadEntry(10).toList(emissions) }

        store.apply(SyncPlan(itemIdsToDelete = setOf(10)))

        assertEquals(listOf(10L), emissions.map { it?.entry?.item?.id })
    }

    @Test
    fun `an entry that arrives after it was missing is shown`() = runTest {
        val emissions = mutableListOf<OpenedEntry?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { loadEntry(10).toList(emissions) }

        stored(item(10, 1))

        assertEquals(listOf(null, 10L), emissions.map { it?.entry?.item?.id })
    }
}
