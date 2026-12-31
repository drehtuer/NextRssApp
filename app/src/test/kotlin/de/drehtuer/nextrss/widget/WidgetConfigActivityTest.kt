package de.drehtuer.nextrss.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.fontSize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** home-widget "Choosing the widget's list" and "Changing the widget's list" (design.md §9). */
@RunWith(RobolectricTestRunner::class)
class WidgetConfigActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = TestApplication.current
    private val container = app.container
    private var scenario: ActivityScenario<WidgetConfigActivity>? = null
    private val starredOfComic = EntryList(StateFilter.STARRED, EntrySource.Feed(1))

    @After
    fun close() {
        scenario?.close()
    }

    private fun string(id: Int) = app.getString(id)

    /** Logged in, with feed 1 "Example Comic" in folder 5 "Comics" and feed 2 "Blog". */
    private fun loggedIn() = runBlocking {
        awaitValue(container.account.state) { it != AccountState.Loading }
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(
            SyncPlan(
                listOf(feed(1, "Example Comic", folderId = 5), feed(2, "Blog")),
                itemsToUpsert = listOf(item(10, 1)),
                foldersToUpsert = listOf(folder(5, "Comics")),
            ),
        )
    }

    private fun launch(appWidgetId: Int? = 7) {
        val intent = Intent(app, WidgetConfigActivity::class.java)
        appWidgetId?.let { intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, it) }
        scenario = ActivityScenario.launchActivityForResult(intent)
    }

    /** Waits until the sources are shown, up to [source], which may be below the screen's end. */
    private fun waitForSource(source: EntrySource) = compose.waitUntil(timeoutMillis = 5_000) {
        runCatching { compose.onNodeWithTag(WidgetConfigTags.LIST).performScrollToNode(hasTestTag(tag(source))) }
            .isSuccess
    }

    private fun tag(source: EntrySource) = WidgetConfigTags.source(source)

    private fun state(filter: StateFilter) =
        compose.onNodeWithTag(WidgetConfigTags.LIST).performScrollToNode(hasTestTag(WidgetConfigTags.state(filter)))
            .let { compose.onNodeWithTag(WidgetConfigTags.state(filter)) }

    private fun source(source: EntrySource) =
        compose.onNodeWithTag(WidgetConfigTags.LIST).performScrollToNode(hasTestTag(tag(source)))
            .let { compose.onNodeWithTag(tag(source)) }

    /** The activity has finished with `RESULT_OK` for the widget 7. */
    private fun assertFinishedOk() {
        val result = requireNotNull(scenario).result
        assertEquals(Activity.RESULT_OK, result.resultCode)
        assertEquals(7, result.resultData.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
    }

    @Test
    fun `choosing Unread and one feed stores that list for the widget (Place a widget for one feed)`() {
        loggedIn()
        launch()
        waitForSource(EntrySource.Feed(1))

        source(EntrySource.Folder(5)).assertTextEquals("Comics")
        source(EntrySource.Feed(2)).assertTextEquals("Blog")
        source(EntrySource.Feed(1)).performClick()
        state(StateFilter.STARRED).performClick()
        state(StateFilter.UNREAD).performClick()
        source(EntrySource.Feed(1)).assertIsSelected()
        compose.onNodeWithText(string(R.string.widget_config_done)).assertIsEnabled().performClick()

        assertFinishedOk()
        val unreadOfComic = EntryList(StateFilter.UNREAD, EntrySource.Feed(1))
        awaitTrue { app.settings.settings.value.widgetLists == mapOf(7 to unreadOfComic) }
    }

    @Test
    fun `a new widget preselects all unread, and cancelling stores nothing (Place a widget without choosing)`() {
        loggedIn()
        launch()
        waitForSource(EntrySource.All)

        state(StateFilter.UNREAD).assertIsSelected()
        state(StateFilter.STARRED).assertIsNotSelected()
        source(EntrySource.All).assertIsSelected()
        source(EntrySource.Folder(5)).performClick()
        compose.onNodeWithText(string(R.string.action_cancel)).performClick()

        assertFinishedOk()
        assertEquals(0, app.settings.updates)
        assertEquals(EntryList.DEFAULT, app.settings.settings.value.widgetList(7))
    }

    @Test
    fun `reconfiguring preselects the current list, and Back keeps it (Cancel reconfiguring a widget)`() {
        loggedIn()
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to starredOfComic))
        launch()
        waitForSource(EntrySource.Feed(1))

        state(StateFilter.STARRED).assertIsSelected()
        source(EntrySource.Feed(1)).assertIsSelected()
        source(EntrySource.All).assertIsNotSelected()
        state(StateFilter.UNREAD).performClick()
        Espresso.pressBackUnconditionally()

        assertFinishedOk()
        assertEquals(0, app.settings.updates)
        assertEquals(starredOfComic, app.settings.settings.value.widgetList(7))
    }

    @Test
    fun `reconfiguring to Starred replaces the widget's list (Reconfigure a widget)`() {
        loggedIn()
        app.settings.settings.value = ReaderSettings(widgetLists = mapOf(7 to EntryList(StateFilter.UNREAD)))
        launch()
        waitForSource(EntrySource.Feed(1))

        state(StateFilter.STARRED).performClick()
        compose.onNodeWithText(string(R.string.widget_config_done)).performClick()

        assertFinishedOk()
        awaitTrue { app.settings.settings.value.widgetList(7) == EntryList(StateFilter.STARRED) }
    }

    @Test
    fun `the close button cancels as well`() {
        loggedIn()
        launch()
        waitForSource(EntrySource.All)

        compose.onNodeWithContentDescription(string(R.string.action_cancel)).performClick()

        assertFinishedOk()
        assertEquals(0, app.settings.updates)
    }

    @Test
    fun `while logged out only all feeds can be chosen (Placed while logged out)`() {
        awaitValue(container.account.state) { it == AccountState.LoggedOut }
        launch()
        waitForSource(EntrySource.All)

        compose.onNodeWithText(string(R.string.widget_config_logged_out)).assertExists()
        compose.onNodeWithText(string(R.string.widget_all_feeds)).assertExists()
        compose.onAllNodes(hasTestTag(tag(EntrySource.All))).assertCountEquals(1)
        compose.onAllNodes(hasTestTag(tag(EntrySource.Feed(1)))).assertCountEquals(0)
        state(StateFilter.STARRED).performClick()
        compose.onNodeWithText(string(R.string.widget_config_done)).performClick()

        assertFinishedOk()
        awaitTrue { app.settings.settings.value.widgetList(7) == EntryList(StateFilter.STARRED) }
    }

    @Test
    fun `without a widget id the activity finishes without a result`() {
        launch(appWidgetId = null)
        assertEquals(Activity.RESULT_CANCELED, requireNotNull(scenario).result.resultCode)
    }

    @Test
    fun `nothing is shown before the text size is read, then the app in that size (App restarted)`() {
        app.settings.settings.value = ReaderSettings(appTextSize = UiTextSize.P130)
        val gate = CompletableDeferred<Unit>().also { app.gatedSettings.gate = it }
        launch()
        awaitValue(container.account.state) { it == AccountState.LoggedOut }
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.widget_config_title)).assertDoesNotExist()

        gate.complete(Unit)

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(string(R.string.widget_config_title))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(18f * 1.3f, compose.onNodeWithText(string(R.string.widget_config_title)).fontSize().value, 0.01f)
    }
}
