package de.drehtuer.nextrss.ui.entries

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.settings.FakeSettingsStore
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.LargestText
import de.drehtuer.nextrss.ui.assertFitsVertically
import de.drehtuer.nextrss.ui.theme.LocalCompactRows
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** entry-list "Compact entry list". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompactRowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val entry = EntrySummary(1, "Episode 42", "Example Comic", 100, unread = true, starred = true)
    private val state = EntryListState(EntryList.DEFAULT, ListTitle.AllFeeds, listOf(entry), false, null)

    @androidx.compose.runtime.Composable
    private fun Screen() =
        EntryListScreen(state, sources = null, entryMissing = false, actions = object : EntryListActions {})

    private fun row() = compose.onNodeWithTag(EntryListTags.ROW)

    private fun rowHeight(): Dp = row().getUnclippedBoundsInRoot().height

    @Test
    fun `a compact row is lower, but at least 48 dp high (More entries on the screen)`() {
        var compact by mutableStateOf(false)
        compose.setContent {
            NextRssTheme(UiTextSize.P100) { CompositionLocalProvider(LocalCompactRows provides compact) { Screen() } }
        }
        assertEquals(72f, rowHeight().value, 0.5f)

        compact = true
        compose.waitForIdle()

        assertTrue("${rowHeight()}", rowHeight() >= 48.dp && rowHeight() <= 56.dp)
        compose.onNodeWithText("Episode 42", useUnmergedTree = true).assertFitsVertically(row())
        compose.onNodeWithText("Example Comic", useUnmergedTree = true).assertFitsVertically(row())
    }

    @Test
    fun `the largest text fits into a compact row (app-settings Largest text)`() {
        compose.setContent { LargestText { CompositionLocalProvider(LocalCompactRows provides true) { Screen() } } }
        compose.onNodeWithText("Episode 42", useUnmergedTree = true).assertFitsVertically(row())
        compose.onNodeWithText("Example Comic", useUnmergedTree = true).assertFitsVertically(row())
    }

    @Test
    fun `the stored choice applies from the first frame and follows a change (Compact from the start)`() {
        val settings = FakeSettingsStore(ReaderSettings(compactList = true))
        val seen = mutableListOf<Boolean>()
        compose.setContent { NextRssTheme(settings) { seen += LocalCompactRows.current } }
        compose.waitForIdle()
        assertEquals(setOf(true), seen.toSet())

        settings.settings.value = ReaderSettings(compactWidget = true)
        compose.waitForIdle()
        assertEquals(false, seen.last())
    }
}
