package de.drehtuer.nextrss.domain.entry

import org.jsoup.Jsoup

/**
 * The order of the entry list and the widget: all feeds mixed, newest publish date first; entries published at the
 * same time by id, highest first, so the order does not change between refreshes (entry-list "Mixed list ordered by
 * publish date"). The Room query uses the same order.
 */
val ENTRY_ORDER: Comparator<EntrySummary> =
    compareByDescending<EntrySummary> { it.pubDate }.thenByDescending { it.itemId }

/**
 * An item title as plain text: markup removed, entities decoded, whitespace collapsed. Null if nothing is left, so the
 * UI shows its placeholder (entry-list "Row content").
 */
fun entryTitle(raw: String?): String? {
    if (raw == null) return null
    val text = Jsoup.parse(raw).text().replace(' ', ' ').trim()
    return text.ifEmpty { null }
}
