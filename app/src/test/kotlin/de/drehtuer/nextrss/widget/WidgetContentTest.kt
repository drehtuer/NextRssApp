package de.drehtuer.nextrss.widget

import android.content.Context
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.glance.testing.unit.assertHasStartActivityClickAction
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.glance.text.EmittableText
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.ui.EntryIntents
import de.drehtuer.nextrss.ui.MainActivity
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** home-widget spec, the widget's content in each state. */
@RunWith(RobolectricTestRunner::class)
class WidgetContentTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val entries = listOf(
        EntrySummary(11, "Episode 42", "Example Comic", 200, unread = true, starred = false),
        EntrySummary(10, null, "Other Feed", 100, unread = true, starred = true),
    )
    private val list = EntryList.DEFAULT

    private fun shown(
        entries: List<EntrySummary>,
        refreshing: Boolean = false,
        failed: Boolean = false,
        list: EntryList = this.list,
        title: ListTitle = ListTitle.AllFeeds,
    ) = WidgetState.Entries(list, title, entries, refreshing, failed)

    private fun string(id: Int) = context.getString(id)

    private fun test(
        state: WidgetState,
        textSize: UiTextSize = UiTextSize.P100,
        checks: androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest.() -> Unit,
    ) = runGlanceAppWidgetUnitTest {
        setContext(context)
        provideComposable { WidgetContent(state, WidgetLook(textSize)) }
        checks()
    }

    /** The text node [text] in the font size [sp]. */
    private fun hasTextSize(text: String, sp: Float) = GlanceNodeMatcher<MappedNode>("'$text' in $sp sp") { node ->
        val emittable = node.value.emittable as? EmittableText
        emittable?.text == text && abs(sp - (emittable.style?.fontSize?.value ?: 0f)) < 0.01f
    }

    @Test
    fun `rows show entry title and feed title (Widget matches the app)`() = test(shown(entries)) {
        onNode(hasText("Episode 42")).assertExists()
        onNode(hasText("Example Comic")).assertExists()
        onNode(hasText("Other Feed")).assertExists()
    }

    @Test
    fun `an entry without title shows the placeholder`() = test(shown(entries)) {
        onNode(hasText(string(R.string.entry_untitled))).assertExists()
    }

    @Test
    fun `the entries are in a scrolling list (More entries than fit)`() = test(shown(entries)) {
        onNode(hasTestTag(WidgetTags.LIST)).assertExists()
    }

    @Test
    fun `the texts of a row are 30 percent larger at 130 percent (Larger widget text)`() {
        test(shown(entries)) {
            onNode(hasTextSize("Episode 42", 14f)).assertExists()
            onNode(hasTextSize("Example Comic", 12f)).assertExists()
        }
        test(shown(entries), UiTextSize.P130) {
            onNode(hasTextSize("Episode 42", 14f * 1.3f)).assertExists()
            onNode(hasTextSize("Example Comic", 12f * 1.3f)).assertExists()
        }
    }

    @Test
    fun `tapping a row opens that entry in the app (Tap entry in widget)`() = test(shown(entries)) {
        onNode(hasTestTag(WidgetTags.row(11))).assertHasStartActivityClickAction(EntryIntents.open(context, 11, list))
        onNode(hasTestTag(WidgetTags.row(10))).assertHasStartActivityClickAction(EntryIntents.open(context, 10, list))
    }

    @Test
    fun `the header refresh button starts a sync (Refresh from widget)`() = test(shown(entries)) {
        onNode(hasContentDescription(string(R.string.widget_refresh))).assertHasRunCallbackClickAction<RefreshAction>()
        onNode(hasContentDescription(string(R.string.widget_refresh_failed))).assertDoesNotExist()
    }

    @Test
    fun `while a sync runs the header shows progress instead of the button (Refresh from widget)`() =
        test(shown(entries, refreshing = true)) {
            onNode(hasTestTag(WidgetTags.PROGRESS)).assertExists()
            onNode(hasContentDescription(string(R.string.widget_refresh))).assertDoesNotExist()
            onNode(hasText("Episode 42")).assertExists()
        }

    @Test
    fun `a failed refresh is indicated and the entries stay (Refresh fails)`() = test(shown(entries, failed = true)) {
        onNode(hasContentDescription(string(R.string.widget_refresh_failed))).assertExists()
        onNode(hasContentDescription(string(R.string.widget_refresh))).assertHasRunCallbackClickAction<RefreshAction>()
        onNode(hasText("Episode 42")).assertExists()
    }

    @Test
    fun `nothing unread shows the empty state with the refresh button (Nothing unread)`() = test(shown(emptyList())) {
        onNode(hasText(string(R.string.entries_empty))).assertExists()
        onNode(
            hasContentDescription(string(R.string.widget_refresh)),
        ).assertHasRunCallbackClickAction<RefreshAction>()
    }

    @Test
    fun `without an account the widget says so and opens the login (Not logged in)`() = test(WidgetState.LoggedOut) {
        onNode(hasText(string(R.string.widget_logged_out))).assertExists()
        onNode(hasTestTag(WidgetTags.LOGGED_OUT)).assertHasStartActivityClickAction<MainActivity>()
        onNode(hasContentDescription(string(R.string.widget_refresh))).assertDoesNotExist()
    }

    @Test
    fun `the header opens the widget's list in the app (Open the list from the header)`() = test(shown(emptyList())) {
        onNode(hasTestTag(WidgetTags.TITLE)).assertHasStartActivityClickAction(EntryIntents.showList(context, list))
    }

    @Test
    fun `the header names all feeds and the Unread filter for the default list`() = test(shown(entries)) {
        onNode(hasText(string(R.string.widget_all_feeds))).assertExists()
        onNode(hasText(string(R.string.widget_filter_unread))).assertExists()
        onNode(hasText(string(R.string.app_name))).assertDoesNotExist()
    }

    @Test
    fun `the header names the feed and the Starred filter (Header name)`() {
        val starredOfComic = EntryList(StateFilter.STARRED, EntrySource.Feed(3))
        test(shown(entries, list = starredOfComic, title = ListTitle.Named("Example Comic"))) {
            onNode(hasTestTag(WidgetTags.TITLE)).assertHasStartActivityClickAction(
                EntryIntents.showList(context, starredOfComic),
            )
            onNode(hasText(string(R.string.widget_filter_starred))).assertExists()
            onAllNodes(hasText("Example Comic")).assertCountEquals(2)
            onNode(hasTestTag(WidgetTags.row(11))).assertHasStartActivityClickAction(
                EntryIntents.open(context, 11, starredOfComic),
            )
        }
    }

    @Test
    fun `starred entries show the star marker, the others none (Widget shows its own list)`() = test(shown(entries)) {
        onNode(hasTestTag(WidgetTags.star(10))).assertExists()
        onNode(hasTestTag(WidgetTags.star(11))).assertDoesNotExist()
        onNode(hasContentDescription(string(R.string.widget_starred))).assertExists()
    }

    @Test
    fun `an empty Starred widget says nothing starred, with the refresh button (Nothing starred)`() =
        test(shown(emptyList(), list = EntryList(StateFilter.STARRED))) {
            onNode(hasText(string(R.string.widget_empty_starred))).assertExists()
            onNode(hasText(string(R.string.entries_empty))).assertDoesNotExist()
            onNode(
                hasContentDescription(string(R.string.widget_refresh)),
            ).assertHasRunCallbackClickAction<RefreshAction>()
        }

    @Test
    fun `an empty Read list says nothing read`() = test(shown(emptyList(), list = EntryList(StateFilter.READ))) {
        onNode(hasText(string(R.string.widget_empty_read))).assertExists()
        onNode(hasText(string(R.string.widget_filter_read))).assertExists()
    }

    @Test
    fun `without an account the header opens the app, which shows the login`() = test(WidgetState.LoggedOut) {
        onNode(hasText(string(R.string.app_name))).assertExists()
        onNode(hasTestTag(WidgetTags.TITLE)).assertHasStartActivityClickAction<MainActivity>()
    }

    @Test
    fun `the loading state has the header, but no login hint or empty state`() = test(WidgetState.Loading) {
        onNode(hasText(string(R.string.app_name))).assertExists()
        onNode(hasText(string(R.string.widget_logged_out))).assertDoesNotExist()
        onNode(hasText(string(R.string.entries_empty))).assertDoesNotExist()
    }
}
