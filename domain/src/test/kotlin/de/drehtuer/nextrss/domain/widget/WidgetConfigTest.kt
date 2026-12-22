package de.drehtuer.nextrss.domain.widget

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.SourceRow
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.settings.FakeSettingsStore
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** home-widget "Choosing the widget's list" and "Changing the widget's list". */
class WidgetConfigTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)
    private val loggedIn = AccountState.LoggedIn(credentials)
    private val comics = folder(5, "Comics")
    private val feedA = feed(1, "Example Comic", folderId = comics.id)
    private val feedB = feed(2, "Blog")
    private val folders = listOf(comics)
    private val feeds = listOf(feedA, feedB)
    private val starredOfA = EntryList(StateFilter.STARRED, EntrySource.Feed(feedA.id))
    private val allFeeds = SourceRow(EntrySource.All, ListTitle.AllFeeds, unreadCount = 0, level = 0)

    private fun choosing(
        settings: ReaderSettings = ReaderSettings(),
        account: AccountState = loggedIn,
        appWidgetId: Int = 7,
    ) = widgetConfigState(account, settings, appWidgetId, folders, feeds) as WidgetConfigState.Choosing

    @Test
    fun `before the account is read there is nothing to choose yet`() {
        assertEquals(
            WidgetConfigState.Loading,
            widgetConfigState(AccountState.Loading, ReaderSettings(), 7, folders, feeds),
        )
    }

    @Test
    fun `a new widget preselects all unread entries (Place a widget without choosing)`() {
        val state = choosing(ReaderSettings(widgetLists = mapOf(8 to starredOfA)))
        assertEquals(EntryList.DEFAULT, state.preselected)
    }

    @Test
    fun `a placed widget preselects its current list (Reconfigure a widget)`() {
        val state = choosing(ReaderSettings(widgetLists = mapOf(7 to starredOfA)))
        assertEquals(starredOfA, state.preselected)
    }

    @Test
    fun `the state filters are Unread and Starred`() {
        assertEquals(WIDGET_STATE_FILTERS, choosing().states)
    }

    @Test
    fun `the sources are all feeds, the folders with their feeds and the feeds without folder, without counts`() {
        assertEquals(
            listOf(
                allFeeds,
                SourceRow(EntrySource.Folder(5), ListTitle.Named("Comics"), unreadCount = 0, level = 0),
                SourceRow(EntrySource.Feed(1), ListTitle.Named("Example Comic"), unreadCount = 0, level = 1),
                SourceRow(EntrySource.Feed(2), ListTitle.Named("Blog"), unreadCount = 0, level = 0),
            ),
            choosing().sources,
        )
        assertFalse(choosing().loggedOut)
    }

    @Test
    fun `a rejected account still offers the stored folders and feeds`() {
        val state = choosing(account = AccountState.NeedsReconnect(credentials))
        assertEquals(4, state.sources.size)
        assertFalse(state.loggedOut)
    }

    @Test
    fun `while logged out only all feeds can be chosen (Placed while logged out)`() {
        val state = choosing(ReaderSettings(widgetLists = mapOf(7 to starredOfA)), account = AccountState.LoggedOut)
        assertEquals(listOf(allFeeds), state.sources)
        assertEquals(EntryList(StateFilter.STARRED, EntrySource.All), state.preselected)
        assertTrue(state.loggedOut)
    }

    @Test
    fun `a stored source that no longer exists preselects all feeds with the same state`() {
        val gone = EntryList(StateFilter.STARRED, EntrySource.Folder(99))
        val state = choosing(ReaderSettings(widgetLists = mapOf(7 to gone)))
        assertEquals(EntryList(StateFilter.STARRED), state.preselected)
    }

    @Test
    fun `a stored state a widget cannot show preselects Unread with the same source`() {
        val read = EntryList(StateFilter.READ, EntrySource.Feed(feedB.id))
        assertEquals(
            EntryList(StateFilter.UNREAD, EntrySource.Feed(feedB.id)),
            choosing(ReaderSettings(widgetLists = mapOf(7 to read))).preselected,
        )
    }

    @Test
    fun `choosing stores the list of that widget only (Place a widget for one feed)`() = runTest {
        val store = FakeSettingsStore(ReaderSettings(widgetLists = mapOf(8 to EntryList.DEFAULT)))
        val unreadOfA = EntryList(StateFilter.UNREAD, EntrySource.Feed(feedA.id))

        ConfigureWidget(store)(7, unreadOfA)

        assertEquals(mapOf(7 to unreadOfA, 8 to EntryList.DEFAULT), store.settings.value.widgetLists)
        assertEquals(1, store.updates)
    }

    @Test
    fun `choosing replaces the list of a placed widget (Reconfigure a widget)`() = runTest {
        val store = FakeSettingsStore(ReaderSettings(widgetLists = mapOf(7 to EntryList.DEFAULT)))

        ConfigureWidget(store)(7, EntryList(StateFilter.STARRED))

        assertEquals(EntryList(StateFilter.STARRED), store.settings.value.widgetList(7))
    }

    @Test
    fun `a widget cannot be given a state it cannot show`() {
        val store = FakeSettingsStore()
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { ConfigureWidget(store)(7, EntryList(StateFilter.READ)) }
        }
        assertEquals(0, store.updates)
    }

    @Test
    fun `removing widgets forgets their lists and keeps the others`() = runTest {
        val store = FakeSettingsStore(ReaderSettings(widgetLists = mapOf(7 to starredOfA, 8 to EntryList.DEFAULT)))

        ConfigureWidget(store).removed(listOf(7, 9))

        assertEquals(mapOf(8 to EntryList.DEFAULT), store.settings.value.widgetLists)
        assertEquals(1, store.updates)
    }

    @Test
    fun `the shown lists are every stored list and all unread for widgets without one (Two widgets)`() {
        val settings = ReaderSettings(widgetLists = mapOf(7 to starredOfA, 8 to starredOfA))
        assertEquals(setOf(starredOfA, EntryList.DEFAULT), shownWidgetLists(settings))
        assertEquals(setOf(EntryList.DEFAULT), shownWidgetLists(ReaderSettings()))
    }
}
