package de.drehtuer.nextrss.domain.entry

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class EntryRulesTest {
    private fun summary(id: Long, feed: String, pubDate: Long) =
        EntrySummary(id, "e$id", feed, pubDate, unread = true, starred = false)

    @Test
    fun `entries of all feeds are mixed, newest first (entry-list Entries from several feeds)`() {
        val a10 = summary(1, "A", 10 * 3600)
        val b09 = summary(2, "B", 9 * 3600)
        val b11 = summary(3, "B", 11 * 3600)
        assertEquals(listOf(b11, a10, b09), listOf(a10, b09, b11).sortedWith(ENTRY_ORDER))
    }

    @Test
    fun `entries with the same publish date are ordered by id, highest first, so the order is stable`() {
        val first = summary(7, "A", 100)
        val second = summary(9, "B", 100)
        assertEquals(listOf(second, first), listOf(first, second).sortedWith(ENTRY_ORDER))
        assertEquals(listOf(second, first), listOf(second, first).sortedWith(ENTRY_ORDER))
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "Episode 42                    | Episode 42",
            "'  Episode   42 '             | Episode 42",
            "Tom &amp; Jerry               | Tom & Jerry",
            "<b>Bold</b> title             | Bold title",
            "a &lt; b                      | a < b",
            "Caf&eacute; &#8211; open      | Café – open",
            "Line\\none                    | Line one",
        ],
    )
    fun `titles are shown as plain text (entry-list Row content)`(raw: String, expected: String) {
        assertEquals(expected, entryTitle(raw.replace("\\n", "\n")))
    }

    @ParameterizedTest(name = "''{0}''")
    @ValueSource(strings = ["", "   ", "<br>", "&nbsp;"])
    fun `a blank title is no title, so the UI shows its placeholder (entry-list Entry without title)`(raw: String) {
        assertNull(entryTitle(raw))
    }

    @Test
    fun `a missing title is no title`() {
        assertNull(entryTitle(null))
    }
}
