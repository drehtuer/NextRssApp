package de.drehtuer.nextrss.ui.entries

import android.content.Context
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.SourceTree
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.sourceTree
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.ui.theme.BannerTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** entry-list spec. */
@RunWith(RobolectricTestRunner::class)
class EntryListScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val calls = mutableListOf<String>()

    private val actions = object : EntryListActions {
        override fun onRefresh() {
            calls += "refresh"
        }

        override fun onOpen(itemId: Long) {
            calls += "open $itemId"
        }

        override fun onSettings() {
            calls += "settings"
        }

        override fun onReconnect() {
            calls += "reconnect"
        }

        override fun onEntryMissingShown() {
            calls += "missing shown"
        }

        override fun onSource(source: EntrySource) {
            calls += "source $source"
        }

        override fun onFilter(filter: StateFilter) {
            calls += "filter $filter"
        }
    }

    private fun show(
        state: EntryListState?,
        entryMissing: Boolean = false,
        sources: SourceTree? = null,
        drawer: DrawerState? = null,
    ) = compose.setContent {
        EntryListScreen(
            state = state,
            sources = sources,
            entryMissing = entryMissing,
            actions = actions,
            drawerState = drawer ?: rememberDrawerState(DrawerValue.Closed),
        )
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun summary(itemId: Long, title: String?, feedTitle: String, pubDate: Long) =
        EntrySummary(itemId, title, feedTitle, pubDate, unread = true, starred = false)

    private fun listed(
        vararg entries: EntrySummary,
        refreshing: Boolean = false,
        problem: SyncProblem? = null,
        list: EntryList = EntryList.DEFAULT,
        title: ListTitle = ListTitle.AllFeeds,
    ) = EntryListState(list, title, entries.toList(), refreshing, problem)

    @Test
    fun `a row shows the entry title and the feed title (Row shows title and source)`() {
        show(listed(summary(1, "Episode 42", "Example Comic", 100)))
        compose.onNodeWithText("Episode 42").assertIsDisplayed()
        compose.onNodeWithText("Example Comic").assertIsDisplayed()
    }

    @Test
    fun `an entry without title shows a placeholder (Entry without title)`() {
        show(listed(summary(1, null, "Example Comic", 100)))
        text(R.string.entry_untitled).assertIsDisplayed()
    }

    @Test
    fun `rows keep the given order (Entries from several feeds)`() {
        show(
            listed(summary(3, "B 11:00", "B", 1100), summary(1, "A 10:00", "A", 1000), summary(2, "B 09:00", "B", 900)),
        )
        val rows = compose.onAllNodesWithTag(EntryListTags.ROW).fetchSemanticsNodes()
        assertEquals(3, rows.size)
        compose.onAllNodesWithTag(EntryListTags.ROW)[0].assert(hasText("B 11:00"))
        compose.onAllNodesWithTag(EntryListTags.ROW)[1].assert(hasText("A 10:00"))
        compose.onAllNodesWithTag(EntryListTags.ROW)[2].assert(hasText("B 09:00"))
    }

    @Test
    fun `tapping a row opens the entry (Tap opens entry)`() {
        show(listed(summary(7, "Episode 42", "Example Comic", 100)))
        compose.onNodeWithText("Episode 42").performClick()
        assertEquals(listOf("open 7"), calls)
    }

    @Test
    fun `pulling down refreshes (Pull-to-refresh starts sync)`() {
        show(listed(summary(7, "Episode 42", "Example Comic", 100)))
        compose.onNodeWithTag(EntryListTags.LIST).performTouchInput { swipeDown() }
        assertEquals(listOf("refresh"), calls)
    }

    @Test
    fun `the empty state can be pulled down too`() {
        show(listed())
        compose.onNodeWithTag(EntryListTags.LIST).performTouchInput { swipeDown() }
        assertEquals(listOf("refresh"), calls)
    }

    @Test
    fun `a running sync shows the progress indicator`() {
        show(listed(summary(7, "Episode 42", "Example Comic", 100), refreshing = true))
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
    }

    @Test
    fun `no indicator while no sync runs`() {
        show(listed(summary(7, "Episode 42", "Example Comic", 100)))
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
    }

    @Test
    fun `nothing unread shows the empty state (Everything read)`() {
        show(listed())
        text(R.string.entries_empty).assertIsDisplayed()
        text(R.string.entries_empty_hint).assertIsDisplayed()
    }

    @Test
    fun `before the entries are read neither rows nor the empty state are shown`() {
        show(null)
        text(R.string.entries_empty).assertDoesNotExist()
        compose.onAllNodesWithTag(EntryListTags.ROW).assertCountEquals(0)
    }

    @Test
    fun `an unreachable server is reported and the entries stay (No network)`() {
        show(listed(summary(7, "Episode 42", "Example Comic", 100), problem = SyncProblem.UNREACHABLE))
        text(R.string.error_unreachable).assertIsDisplayed()
        compose.onNodeWithText("Episode 42").assertIsDisplayed()
    }

    @Test
    fun `an unreachable server is shown in the offline style, not as an error`() {
        show(listed(problem = SyncProblem.UNREACHABLE))
        compose.onNodeWithTag(BannerTags.OFFLINE).assertIsDisplayed()
        compose.onNodeWithTag(BannerTags.ERROR).assertDoesNotExist()
    }

    @Test
    fun `a server error is shown in the error style`() {
        show(listed(problem = SyncProblem.SERVER_ERROR))
        compose.onNodeWithTag(BannerTags.ERROR).assertIsDisplayed()
        compose.onNodeWithTag(BannerTags.OFFLINE).assertDoesNotExist()
    }

    @Test
    fun `rejected credentials are shown in the error style`() {
        show(listed(problem = SyncProblem.RECONNECT))
        compose.onNodeWithTag(BannerTags.ERROR).assertIsDisplayed()
    }

    @Test
    fun `without a problem no banner is shown`() {
        show(listed())
        compose.onNodeWithTag(BannerTags.ERROR).assertDoesNotExist()
        compose.onNodeWithTag(BannerTags.OFFLINE).assertDoesNotExist()
    }

    @Test
    fun `a server error is reported`() {
        show(listed(problem = SyncProblem.SERVER_ERROR))
        text(R.string.entries_sync_failed).assertIsDisplayed()
    }

    @Test
    fun `rejected credentials offer to reconnect (App password revoked)`() {
        show(listed(problem = SyncProblem.RECONNECT))
        text(R.string.entries_reconnect_message).assertIsDisplayed()
        text(R.string.entries_reconnect).performClick()
        assertEquals(listOf("reconnect"), calls)
    }

    @Test
    fun `settings are reachable from the list (Open settings)`() {
        show(listed())
        compose.onNodeWithContentDescription(context.getString(R.string.settings_title)).performClick()
        assertEquals(listOf("settings"), calls)
    }

    @Test
    fun `an entry that is no longer available is reported once (Entry no longer available)`() {
        show(listed(), entryMissing = true)
        text(R.string.entry_missing).assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 10_000) { "missing shown" in calls }
    }

    // Phase 2: drawer, filter control, title, row styles, empty states.

    private val tree = sourceTree(
        folders = listOf(folder(5, "Comics")),
        feeds = listOf(feed(1, "Example Comic", folderId = 5), feed(2, "Other Comic", folderId = 5), feed(3, "News")),
        unreadCounts = mapOf(1L to 4, 3L to 2),
    )

    private fun sourceRow(title: String) = compose.onNode(hasTestTag(EntryListTags.SOURCE) and hasText(title))

    private fun openDrawer(): DrawerState {
        val drawer = DrawerState(DrawerValue.Open)
        show(listed(), sources = tree, drawer = drawer)
        return drawer
    }

    @Test
    fun `the menu button opens the drawer`() {
        show(listed(), sources = tree)
        compose.onNodeWithContentDescription(context.getString(R.string.entries_open_drawer)).performClick()
        compose.waitForIdle()
        sourceRow("Comics").assertIsDisplayed()
    }

    @Test
    fun `the drawer lists all feeds, folders with their feeds, then feeds without folder (Choosing the source)`() {
        openDrawer()
        val rows = compose.onAllNodesWithTag(EntryListTags.SOURCE)
        rows.assertCountEquals(5)
        listOf(context.getString(R.string.entries_all_feeds), "Comics", "Example Comic", "Other Comic", "News")
            .forEachIndexed { index, title -> rows[index].assert(hasText(title)) }
    }

    @Test
    fun `each source shows its unread count (Counts in the drawer)`() {
        openDrawer()
        sourceRow("Example Comic").assert(hasText("4"))
        sourceRow("Comics").assert(hasText("4"))
        sourceRow("News").assert(hasText("2"))
        sourceRow("Other Comic").assert(hasText("0"))
        sourceRow(context.getString(R.string.entries_all_feeds)).assert(hasText("6"))
    }

    @Test
    fun `feeds of a folder are indented below it`() {
        openDrawer()
        val folderLeft = sourceRow("Comics").fetchSemanticsNode().boundsInRoot.left
        val feedLeft = sourceRow("Example Comic").fetchSemanticsNode().boundsInRoot.left
        val withoutFolderLeft = sourceRow("News").fetchSemanticsNode().boundsInRoot.left
        assertTrue("feed at $feedLeft, folder at $folderLeft", feedLeft > folderLeft)
        assertEquals(folderLeft, withoutFolderLeft)
    }

    @Test
    fun `choosing a folder reports it and closes the drawer (Open a folder)`() {
        val drawer = openDrawer()
        sourceRow("Comics").performClick()
        compose.waitForIdle()
        assertEquals(listOf("source ${EntrySource.Folder(5)}"), calls)
        assertEquals(DrawerValue.Closed, drawer.currentValue)
    }

    @Test
    fun `the drawer marks the current source`() {
        val drawer = DrawerState(DrawerValue.Open)
        show(
            listed(list = EntryList(source = EntrySource.Feed(3)), title = ListTitle.Named("News")),
            sources = tree,
            drawer = drawer,
        )
        sourceRow("News").assertIsSelected()
        sourceRow("Comics").assertIsNotSelected()
        sourceRow(context.getString(R.string.entries_all_feeds)).assertIsNotSelected()
    }

    @Test
    fun `before the sources are read the drawer has no rows`() {
        val drawer = DrawerState(DrawerValue.Open)
        show(listed(), drawer = drawer)
        compose.onAllNodesWithTag(EntryListTags.SOURCE).assertCountEquals(0)
    }

    @Test
    fun `the top bar shows the name of a feed (Title of a feed list)`() {
        show(listed(list = EntryList(source = EntrySource.Feed(1)), title = ListTitle.Named("Example Comic")))
        compose.onNodeWithText("Example Comic").assertIsDisplayed()
    }

    @Test
    fun `the top bar shows All feeds for all feeds`() {
        show(listed())
        text(R.string.entries_all_feeds).assertIsDisplayed()
    }

    @Test
    fun `the filter control offers Unread, Read and Starred and marks the active one`() {
        show(listed(list = EntryList(StateFilter.READ)))
        text(R.string.entries_filter_unread).assertIsNotSelected()
        text(R.string.entries_filter_read).assertIsSelected()
        text(R.string.entries_filter_starred).assertIsNotSelected()
    }

    @Test
    fun `choosing Starred reports it (Switch to starred)`() {
        show(listed())
        text(R.string.entries_filter_starred).performClick()
        assertEquals(listOf("filter ${StateFilter.STARRED}"), calls)
    }

    @Test
    fun `no filter control is shown before the entries are read`() {
        show(null)
        compose.onNodeWithTag(EntryListTags.FILTER).assertDoesNotExist()
    }

    @Test
    fun `a starred row shows the star marker, an unstarred one does not`() {
        show(listed(summary(1, "Starred one", "A", 200).copy(starred = true), summary(2, "Plain one", "A", 100)))
        val star = hasContentDescription(context.getString(R.string.entry_starred))
        compose.onNode(hasTestTag(EntryListTags.ROW) and hasText("Starred one")).assert(star)
        compose.onNode(hasTestTag(EntryListTags.ROW) and hasText("Plain one")).assert(!star)
    }

    @Test
    fun `a read row is dimmed by colour and weight and says it is read (Starred read entry in the starred list)`() {
        show(
            listed(
                summary(1, "Read one", "A", 200).copy(unread = false, starred = true),
                summary(2, "Unread one", "A", 100),
                list = EntryList(StateFilter.STARRED),
            ),
        )
        val read = titleStyle("Read one")
        val unread = titleStyle("Unread one")
        assertEquals(FontWeight.Normal, read.fontWeight)
        assertEquals(FontWeight.Medium, unread.fontWeight)
        assertNotEquals(unread.color, read.color)
        val readState = SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            context.getString(R.string.entry_state_read),
        )
        compose.onNode(hasTestTag(EntryListTags.ROW) and hasText("Read one")).assert(readState)
        compose.onNode(hasTestTag(EntryListTags.ROW) and hasText("Read one"))
            .assert(hasContentDescription(context.getString(R.string.entry_starred)))
        compose.onNode(hasTestTag(EntryListTags.ROW) and hasText("Unread one")).assert(!readState)
    }

    @Test
    fun `an empty read list says nothing was read`() {
        show(listed(list = EntryList(StateFilter.READ)))
        text(R.string.entries_empty_read).assertIsDisplayed()
        text(R.string.entries_empty_hint).assertIsDisplayed()
        text(R.string.entries_empty).assertDoesNotExist()
    }

    @Test
    fun `an empty starred list says nothing is starred (Nothing starred)`() {
        show(listed(list = EntryList(StateFilter.STARRED)))
        text(R.string.entries_empty_starred).assertIsDisplayed()
        text(R.string.entries_empty_hint).assertIsDisplayed()
    }

    private fun titleStyle(title: String): TextStyle {
        val node = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single().layoutInput.style
    }

    @Test
    fun `the actions do nothing unless a caller overrides them`() {
        val none = object : EntryListActions {}
        none.onRefresh()
        none.onOpen(1)
        none.onSettings()
        none.onReconnect()
        none.onEntryMissingShown()
        none.onSource(EntrySource.All)
        none.onFilter(StateFilter.READ)
    }
}
