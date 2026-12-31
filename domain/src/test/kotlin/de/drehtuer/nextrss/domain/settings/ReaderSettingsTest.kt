package de.drehtuer.nextrss.domain.settings

import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReaderSettingsTest {
    private val comics = folder(5, "Comics")
    private val feedA = feed(1, "Example Comic", folderId = comics.id)
    private val starredOfA = EntryList(StateFilter.STARRED, EntrySource.Feed(feedA.id))
    private val unreadOfComics = EntryList(StateFilter.UNREAD, EntrySource.Folder(comics.id))

    @Test
    fun `without stored settings the app behaves like the MVP, with all unread, immersive off and no widget lists`() {
        assertEquals(
            ReaderSettings(EntryList(StateFilter.UNREAD, EntrySource.All), immersive = false, widgetLists = emptyMap()),
            ReaderSettings(),
        )
    }

    @Test
    fun `a widget without a stored list shows all unread entries (home-widget Place a widget without choosing)`() {
        val settings = ReaderSettings(widgetLists = mapOf(7 to starredOfA))
        assertEquals(starredOfA, settings.widgetList(7))
        assertEquals(EntryList.DEFAULT, settings.widgetList(8))
    }

    @Test
    fun `a widget's list is stored and replaced per widget (home-widget Two widgets, Reconfigure a widget)`() {
        val settings = ReaderSettings().withWidgetList(7, starredOfA).withWidgetList(8, unreadOfComics)
        assertEquals(mapOf(7 to starredOfA, 8 to unreadOfComics), settings.widgetLists)
        assertEquals(EntryList(), settings.withWidgetList(7, EntryList()).widgetList(7))
    }

    @Test
    fun `a removed widget's list is forgotten, the others stay`() {
        val settings = ReaderSettings(widgetLists = mapOf(7 to starredOfA, 8 to unreadOfComics))
        assertEquals(mapOf(8 to unreadOfComics), settings.withoutWidget(7).widgetLists)
        assertEquals(settings, settings.withoutWidget(9))
    }

    @Test
    fun `a list whose source is gone shows all feeds after a sync (entry-filters Source that disappeared)`() {
        val settings = ReaderSettings(
            appList = unreadOfComics,
            immersive = true,
            widgetLists = mapOf(7 to starredOfA, 8 to unreadOfComics, 9 to EntryList(StateFilter.STARRED)),
        )
        assertEquals(
            ReaderSettings(
                appList = EntryList(StateFilter.UNREAD, EntrySource.All),
                immersive = true,
                widgetLists = mapOf(
                    7 to starredOfA,
                    8 to EntryList(StateFilter.UNREAD),
                    9 to EntryList(StateFilter.STARRED),
                ),
            ),
            resolveLists(settings, folders = emptyList(), feeds = listOf(feedA)),
        )
        assertEquals(
            ReaderSettings(
                appList = unreadOfComics,
                immersive = true,
                widgetLists = mapOf(
                    7 to EntryList(StateFilter.STARRED),
                    8 to unreadOfComics,
                    9 to EntryList(StateFilter.STARRED),
                ),
            ),
            resolveLists(settings, folders = listOf(comics), feeds = emptyList()),
        )
    }

    @Test
    fun `settings whose sources all exist are kept as they are`() {
        val settings = ReaderSettings(appList = starredOfA, widgetLists = mapOf(7 to unreadOfComics))
        assertEquals(settings, resolveLists(settings, listOf(comics), listOf(feedA)))
    }

    @Test
    fun `logout resets the app list and every widget source, keeping the states and the reading mode`() {
        val settings = ReaderSettings(
            appList = starredOfA,
            immersive = true,
            widgetLists = mapOf(
                7 to starredOfA,
                8 to unreadOfComics,
            ),
        )
        assertEquals(
            ReaderSettings(
                appList = EntryList.DEFAULT,
                immersive = true,
                widgetLists = mapOf(7 to EntryList(StateFilter.STARRED), 8 to EntryList(StateFilter.UNREAD)),
            ),
            settings.loggedOut(),
        )
    }

    @Test
    fun `the text sizes are 100 percent until they are changed (app-settings Sizes shown)`() {
        assertEquals(UiTextSize.P100, ReaderSettings().appTextSize)
        assertEquals(UiTextSize.P100, ReaderSettings().widgetTextSize)
    }

    @Test
    fun `logout and a sync keep both text sizes (app-settings Logout)`() {
        val settings = ReaderSettings(
            appList = starredOfA,
            appTextSize = UiTextSize.P115,
            widgetTextSize = UiTextSize.P130,
        )
        val reset = settings.copy(appList = EntryList.DEFAULT)
        assertEquals(reset, settings.loggedOut())
        val resolved = settings.copy(appList = EntryList(StateFilter.STARRED))
        assertEquals(resolved, resolveLists(settings, folders = emptyList(), feeds = emptyList()))
    }

    @Test
    fun `rows are not compact until chosen, and logout and a sync keep the choice (Row spacing section)`() {
        assertEquals(false to false, ReaderSettings().run { compactList to compactWidget })
        val settings = ReaderSettings(compactList = true, compactWidget = true)
        assertEquals(settings, settings.loggedOut())
        assertEquals(settings, resolveLists(settings, folders = emptyList(), feeds = emptyList()))
    }

    @Test
    fun `settings are stored as JSON, and missing fields are the defaults`() {
        val settings = ReaderSettings(appList = starredOfA, immersive = true, widgetLists = mapOf(7 to unreadOfComics))
        val json = Json.encodeToString(ReaderSettings.serializer(), settings)
        assertEquals(
            """{"appList":{"state":"STARRED","source":{"type":"feed","feedId":1}},"immersive":true,""" +
                """"widgetLists":{"7":{"source":{"type":"folder","folderId":5}}}}""",
            json,
        )
        assertEquals(settings, Json.decodeFromString(ReaderSettings.serializer(), json))
        assertEquals(ReaderSettings(), Json.decodeFromString(ReaderSettings.serializer(), "{}"))
    }

    @Test
    fun `the fake store starts with the defaults and applies updates`() = runTest {
        val store = FakeSettingsStore()
        assertEquals(ReaderSettings(), store.settings.first())
        store.update { it.copy(immersive = true) }
        assertEquals(ReaderSettings(immersive = true), store.settings.first())
        assertEquals(1, store.updates)
    }
}
