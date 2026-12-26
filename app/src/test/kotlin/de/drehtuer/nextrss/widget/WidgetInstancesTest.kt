package de.drehtuer.nextrss.widget

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.ui.EntryIntents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** home-widget "Two widgets": each instance draws the stored list of its `appWidgetId`. */
@RunWith(RobolectricTestRunner::class)
class WidgetInstancesTest {
    private val app = TestApplication.current
    private val container = app.container
    private val starredOfComic = EntryList(StateFilter.STARRED, EntrySource.Feed(1))

    /** Feed 1 "Example Comic" in folder 5 with unread 10 and starred 12; feed 2 "Blog" with unread 20. */
    @Before
    fun stored() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic", folderId = 5), feed(2, "Blog")),
                itemsToUpsert = listOf(
                    item(10, 1, title = "Episode 42"),
                    item(12, 1, title = "Episode 7", unread = false, starred = true),
                    item(20, 2, title = "Release notes"),
                ),
                foldersToUpsert = listOf(folder(5, "Comics")),
            ),
        )
    }

    /** Renders what the widget [appWidgetId] shows once its entries are read. */
    private fun widget(appWidgetId: Int, checks: GlanceAppWidgetUnitTest.() -> Unit) {
        val state = awaitValue(container.widgetState(appWidgetId)) {
            it is WidgetState.Entries && it.list == app.settings.settings.value.widgetList(appWidgetId)
        }
        runGlanceAppWidgetUnitTest {
            setContext(app)
            provideComposable { WidgetContent(state) }
            checks()
        }
    }

    @Test
    fun `two widgets show their own lists (Two widgets)`() {
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to EntryList.DEFAULT, 8 to starredOfComic))

        widget(7) {
            onNode(hasText(app.getString(R.string.widget_all_feeds))).assertExists()
            onNode(hasText("Episode 42")).assertExists()
            onNode(hasText("Release notes")).assertExists()
            onNode(hasText("Episode 7")).assertDoesNotExist()
        }
        widget(8) {
            onNode(hasText(app.getString(R.string.widget_filter_starred))).assertExists()
            onNode(hasText("Episode 7")).assertExists()
            onNode(hasTestTag(WidgetTags.star(12))).assertExists()
            onNode(hasText("Episode 42")).assertDoesNotExist()
            onNode(hasTestTag(WidgetTags.TITLE)).assertHasStartActivityClickAction(
                EntryIntents.showList(app, starredOfComic),
            )
        }
    }

    @Test
    fun `a widget without a stored list shows all unread entries (Place a widget without choosing)`() {
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(8 to starredOfComic))

        widget(9) {
            onNode(hasText(app.getString(R.string.widget_filter_unread))).assertExists()
            onNode(hasText("Episode 42")).assertExists()
            onNode(hasText("Episode 7")).assertDoesNotExist()
        }
    }

    @Test
    fun `a widget whose list is empty shows the empty state of its filter (Nothing unread, Nothing starred)`() {
        val blog = EntryList(StateFilter.STARRED, EntrySource.Feed(2))
        val comic = EntryList(StateFilter.UNREAD, EntrySource.Folder(5))
        runBlocking { container.markRead(10) }
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to blog, 8 to comic))

        widget(7) {
            onNode(hasText("Blog")).assertExists()
            onNode(hasText(app.getString(R.string.widget_empty_starred))).assertExists()
        }
        widget(8) {
            onNode(hasText("Comics")).assertExists()
            onNode(hasText(app.getString(R.string.entries_empty))).assertExists()
        }
    }

    /** The texts of this view and the views in it. */
    private fun View.texts(): List<String> = when (this) {
        is TextView -> listOf(text.toString())
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }

    @OptIn(ExperimentalGlanceApi::class)
    @Test
    fun `a redraw starts with the list, not with an empty widget (Refresh from widget)`() = runBlocking {
        val gate = CompletableDeferred<Unit>().also { app.gatedSettings.gate = it }
        val frame = async(Dispatchers.Default) {
            NextRssWidget().runComposition(app, sizes = listOf(DpSize(300.dp, 300.dp))).first()
        }
        // Long enough for a widget that does not wait for its list to draw itself without one.
        delay(1_000)
        gate.complete(Unit)
        val first = withTimeout(10_000) { frame.await() }

        val header = first.apply(app, FrameLayout(app)).texts().take(2)

        assertEquals(
            listOf(app.getString(R.string.widget_all_feeds), app.getString(R.string.widget_filter_unread)),
            header,
        )
    }
}
