package de.drehtuer.nextrss.ui.entries

import android.content.Context
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.sync.SyncProblem
import de.drehtuer.nextrss.ui.theme.BannerTags
import org.junit.Assert.assertEquals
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

    private fun show(state: EntryListState?, entryMissing: Boolean = false) = compose.setContent {
        EntryListScreen(
            state = state,
            entryMissing = entryMissing,
            onRefresh = { calls += "refresh" },
            onOpen = { calls += "open $it" },
            onSettings = { calls += "settings" },
            onReconnect = { calls += "reconnect" },
            onEntryMissingShown = { calls += "missing shown" },
        )
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun summary(itemId: Long, title: String?, feedTitle: String, pubDate: Long) =
        EntrySummary(itemId, title, feedTitle, pubDate, unread = true, starred = false)

    private fun listed(vararg entries: EntrySummary, refreshing: Boolean = false, problem: SyncProblem? = null) =
        EntryListState(EntryList.DEFAULT, ListTitle.AllFeeds, entries.toList(), refreshing, problem)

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
}
