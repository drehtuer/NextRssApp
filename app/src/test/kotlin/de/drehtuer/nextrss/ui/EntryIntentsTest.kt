package de.drehtuer.nextrss.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EntryIntentsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val starredComic = EntryList(StateFilter.STARRED, EntrySource.Feed(3))
    private val comics = EntryList(StateFilter.UNREAD, EntrySource.Folder(5))

    private fun link(uri: String) = EntryIntents.parse(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))

    @Test
    fun `the intent of a row opens MainActivity with the entry and the widget's list (Tap entry in widget)`() {
        val intent = EntryIntents.open(context, 42, starredComic)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(DeepLink.Entry(42, starredComic), EntryIntents.parse(intent))
    }

    @Test
    fun `the intent of a header opens MainActivity with the widget's list (Open the list from the header)`() {
        val intent = EntryIntents.showList(context, comics)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(DeepLink.ShowList(comics), EntryIntents.parse(intent))
    }

    @Test
    fun `the intents of different entries or lists differ, so each is its own pending intent`() {
        assertNotEquals(EntryIntents.open(context, 1, comics).data, EntryIntents.open(context, 2, comics).data)
        assertNotEquals(EntryIntents.open(context, 1, comics).data, EntryIntents.open(context, 1, starredComic).data)
        assertNotEquals(EntryIntents.showList(context, comics).data, EntryIntents.showList(context, starredComic).data)
    }

    @Test
    fun `an entry link without a readable list, as the MVP's widget sent it, opens the entry from the default list`() {
        assertEquals(DeepLink.Entry(42, EntryList.DEFAULT), link("nextrss://entry/42"))
        assertEquals(DeepLink.Entry(42, EntryList.DEFAULT), link("nextrss://entry/42?list=broken"))
    }

    @Test
    fun `a list link without a readable list is ignored`() {
        assertNull(link("nextrss://list"))
        assertNull(link("nextrss://list?list=%7B%22state%22%3A%22SOMETHING%22%7D"))
    }

    @Test
    fun `other intents carry nothing to show`() {
        assertNull(EntryIntents.parse(null))
        assertNull(EntryIntents.parse(Intent(context, MainActivity::class.java)))
        assertNull(link("https://example.org/entry/1"))
        assertNull(link("nextrss://other/1"))
        assertNull(link("nextrss://entry/abc"))
        assertNull(link("nextrss://entry/1/2"))
        assertNull(link("nextrss://entry"))
    }

    @Test
    fun `a list is written as its JSON and read back`() {
        val json = EntryListCodec.encode(starredComic)
        assertEquals("""{"state":"STARRED","source":{"type":"feed","feedId":3}}""", json)
        assertEquals(starredComic, EntryListCodec.decode(json))
        assertEquals(EntryList.DEFAULT, EntryListCodec.decode("{}"))
        assertNull(EntryListCodec.decode("not json"))
        assertNull(EntryListCodec.decode("""{"source":{"type":"tag"}}"""))
    }

    @Test
    fun `the navigation type keeps a list in a bundle and in a route`() {
        val bundle = Bundle()
        EntryListNavType.put(bundle, "list", comics)
        assertEquals(comics, EntryListNavType[bundle, "list"])
        assertNull(EntryListNavType[Bundle(), "list"])

        assertEquals(comics, EntryListNavType.parseValue(Uri.decode(EntryListNavType.serializeAsValue(comics))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `the navigation type refuses a route value that is not a list`() {
        EntryListNavType.parseValue("not json")
    }
}
