package de.drehtuer.nextrss.widget

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
import androidx.glance.layout.Column
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.domain.widget.WidgetState
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** home-widget "Widget text size", measured in the views the launcher gets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTextSizeTest {
    private val app = TestApplication.current
    private val container = app.container
    private val density = app.resources.displayMetrics.density

    private fun string(id: Int) = app.getString(id)

    private fun entries(refreshing: Boolean = false, failed: Boolean = false, vararg entries: EntrySummary) =
        WidgetState.Entries(EntryList.DEFAULT, ListTitle.AllFeeds, entries.toList(), refreshing, failed)

    /** Only [content], drawn like the real widget. */
    private class ContentWidget(private val content: @Composable () -> Unit) : GlanceAppWidget() {
        override suspend fun provideGlance(context: android.content.Context, id: GlanceId) =
            provideContent { GlanceTheme { content() } }
    }

    /** The widget's views, laid out in 300 x 300 dp. */
    private fun views(state: WidgetState, size: UiTextSize): View = views { WidgetContent(state, WidgetLook(size)) }

    /** The views of [content], laid out in 300 x 300 dp. */
    @OptIn(ExperimentalGlanceApi::class)
    private fun views(content: @Composable () -> Unit): View = runBlocking {
        val parent = FrameLayout(app)
        val side = (300 * density).toInt()
        val exactly = View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
        ContentWidget(content).runComposition(app, sizes = listOf(DpSize(300.dp, 300.dp))).first()
            .apply(app, parent).apply {
                measure(exactly, exactly)
                layout(0, 0, side, side)
            }
    }

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun View.text(text: String) = all().filterIsInstance<TextView>().first { it.text.toString() == text }

    /** The text size in sp; the system's font size is the default here. */
    private fun View.sp(text: String): Float =
        text(text).textSize / TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, app.resources.displayMetrics)

    /** The height in dp of the header, the first row in the widget's column; it is wide enough to show [title]. */
    private fun View.headerHeight(title: String): Float {
        assertTrue("$title is squeezed", text(title).width >= text(title).layout.getLineWidth(0))
        assertTrue("$title is not shown", text(title).width > 0)
        val column = all().first { it is LinearLayout } as LinearLayout
        return column.getChildAt(0).height / density
    }

    private fun assertSizes(factor: Float, size: UiTextSize) {
        val list = views(entries(), size)
        assertEquals(16f * factor, list.sp(string(R.string.widget_all_feeds)), 0.05f)
        assertEquals(12f * factor, list.sp(string(R.string.widget_filter_unread)), 0.05f)
        assertEquals(14f * factor, list.sp(string(R.string.entries_empty)), 0.05f)
        val loggedOut = views(WidgetState.LoggedOut, size)
        assertEquals(16f * factor, loggedOut.sp(string(R.string.app_name)), 0.05f)
        assertEquals(14f * factor, loggedOut.sp(string(R.string.widget_logged_out)), 0.05f)
    }

    @Test
    fun `at 100 percent the texts are 16, 14 and 12 sp`() = assertSizes(1f, UiTextSize.P100)

    @Test
    fun `at 130 percent header, empty and logged-out state are 30 percent larger (Larger widget text)`() =
        assertSizes(1.3f, UiTextSize.P130)

    @Test
    fun `the header is 48 dp high at 100 percent in every state`() {
        val feeds = string(R.string.widget_all_feeds)
        val name = string(R.string.app_name)
        assertEquals(48f, views(entries(), UiTextSize.P100).headerHeight(feeds), 0.5f)
        assertEquals(48f, views(entries(refreshing = true), UiTextSize.P100).headerHeight(feeds), 0.5f)
        assertEquals(48f, views(entries(failed = true), UiTextSize.P100).headerHeight(feeds), 0.5f)
        assertEquals(48f, views(WidgetState.LoggedOut, UiTextSize.P100).headerHeight(name), 0.5f)
        assertEquals(48f, views(WidgetState.Loading, UiTextSize.P100).headerHeight(name), 0.5f)
    }

    @Test
    fun `at 150 percent the header holds both lines in full height (Header at the largest size)`() {
        val view = views(entries(), UiTextSize.P150)
        val lines = listOf(R.string.widget_all_feeds, R.string.widget_filter_unread).map { view.text(string(it)) }
        lines.forEach { assertTrue("${it.text}: ${it.height} of ${it.layout.height}", it.height >= it.layout.height) }
        val needed = lines.sumOf { it.height } / density
        assertTrue("$needed", needed > 48f)
        assertTrue(view.headerHeight(string(R.string.widget_all_feeds)) >= needed)
    }

    /** The heights in dp of a row's coloured box and of the row with the gap below it. */
    private fun rowHeights(compact: Boolean): Pair<Float, Float> {
        val entry = EntrySummary(1, "Episode 42", "Example Comic", 100, unread = true, starred = false)
        val view = views { Column { EntryRow(entry, EntryList.DEFAULT, compact) } }
        val column = view.all().first { it is LinearLayout } as LinearLayout
        val title = view.text("Episode 42")
        assertTrue(title.height >= title.layout.height)
        val box = generateSequence(title as View) { it.parent as? View }.first { it.background != null }
        return box.height / density to column.getChildAt(0).height / density
    }

    @Test
    fun `compact rows are lower and closer together (Compact widget turned on)`() {
        val (box, withGap) = rowHeights(compact = false)
        val (compactBox, compactWithGap) = rowHeights(compact = true)
        assertEquals(4f, withGap - box, 0.5f)
        assertEquals(2f, compactWithGap - compactBox, 0.5f)
        // 4 dp less padding above and below, and 2 dp less between title and feed.
        assertEquals(10f, box - compactBox, 0.5f)
    }

    @Test
    fun `the first frame already has the stored size (New widget)`() = runBlocking {
        app.settings.settings.value = ReaderSettings(widgetTextSize = UiTextSize.P115)
        val gate = CompletableDeferred<Unit>().also { app.gatedSettings.gate = it }
        awaitValue(container.account.state) { it != AccountState.Loading }

        val view = firstFrameView(app, gate)

        assertEquals(16f * 1.15f, view.sp(string(R.string.app_name)), 0.05f)
    }

    @Test
    fun `changed widget settings redraw the widgets once each, the app's settings do not`() = runBlocking {
        awaitValue(container.account.state) { it != AccountState.Loading }
        val updates = AtomicInteger()
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { WidgetUpdates.run(container.allWidgets) { updates.incrementAndGet() } }
        awaitTrue { updates.get() == 1 }

        app.settings.update { it.copy(appTextSize = UiTextSize.P150) }
        delay(300)
        assertEquals(1, updates.get())

        app.settings.update { it.copy(compactList = true) }
        delay(300)
        assertEquals(1, updates.get())

        app.settings.update { it.copy(widgetTextSize = UiTextSize.P130) }
        awaitTrue { updates.get() == 2 }
        delay(300)
        assertEquals(2, updates.get())
        assertEquals(UiTextSize.P130, container.allWidgets.first().look.textSize)

        app.settings.update { it.copy(compactWidget = true) }
        awaitTrue { updates.get() == 3 }
        delay(300)
        assertEquals(3, updates.get())
        assertEquals(WidgetLook(UiTextSize.P130, compact = true), container.allWidgets.first().look)
        scope.cancel()
    }
}
