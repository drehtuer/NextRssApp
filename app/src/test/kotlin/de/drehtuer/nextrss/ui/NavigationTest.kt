package de.drehtuer.nextrss.ui

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.login.PollResult
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.entries.EntryListTags
import de.drehtuer.nextrss.ui.entry.EntryTags
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** MainActivity and its navigation (design.md §11). */
@RunWith(RobolectricTestRunner::class)
class NavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val app = TestApplication.current
    private val container = app.container
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun close() {
        scenario?.close()
    }

    private fun string(id: Int) = context.getString(id)

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitUntilGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()
    }

    private fun loggedInWith(vararg titles: String, more: List<Item> = emptyList()) = runBlocking {
        container.account.state.first { it != AccountState.Loading }
        container.account.loggedIn(TestApplication.CREDENTIALS)
        val items = titles.mapIndexed { i, title -> item(10L + i, 1, title = title, pubDate = 1_000L - i) }
        container.localStore.apply(
            SyncPlan(listOf(feed(1, "Example Comic"), feed(2, "Other Feed")), itemsToUpsert = items + more),
        )
    }

    private fun launch(intent: Intent = Intent(context, MainActivity::class.java)) {
        scenario = ActivityScenario.launch(intent)
    }

    @Test
    fun `without an account the app starts at the login`() {
        launch()
        waitFor(string(R.string.login_title))
    }

    @Test
    fun `with an account the app starts at the entry list (Credentials survive restart)`() {
        loggedInWith("Episode 42")
        launch()
        waitFor("Episode 42")
    }

    @Test
    fun `an opened entry is gone from the list when going back (Returning from a read entry)`() {
        loggedInWith("Episode 42", "Episode 41")
        launch()
        waitFor("Episode 42")

        compose.onNodeWithText("Episode 42").performClick()
        waitFor("Example Comic")
        compose.onNodeWithContentDescription(string(R.string.action_back)).performClick()

        waitFor("Episode 41")
        waitUntilGone("Episode 42")
    }

    @Test
    fun `system back from an entry leads to the list too`() {
        loggedInWith("Episode 42", "Episode 41")
        launch()
        waitFor("Episode 42")
        compose.onNodeWithText("Episode 42").performClick()
        waitFor("Example Comic")

        Espresso.pressBack()

        waitFor("Episode 41")
    }

    @Test
    fun `settings and licenses are reached from the list and left with back (Open settings)`() {
        loggedInWith("Episode 42")
        launch()
        waitFor("Episode 42")

        compose.onNodeWithContentDescription(string(R.string.settings_title)).performClick()
        waitFor(TestApplication.CREDENTIALS.serverUrl)
        compose.onNodeWithText(string(R.string.settings_licenses)).performScrollTo().performClick()
        waitFor(string(R.string.licenses_third_party))
        compose.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        waitFor(TestApplication.CREDENTIALS.serverUrl)
        compose.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        waitFor("Episode 42")
    }

    @Test
    fun `an entry tapped in the widget opens on top of the list and is marked read (Tap entry in widget)`() {
        loggedInWith("Episode 42", "Episode 41")
        launch(EntryIntents.open(context, 10, EntryList.DEFAULT))

        waitFor("Example Comic")
        compose.onNodeWithText("Episode 42").assertExists()
        compose.onNodeWithContentDescription(string(R.string.action_back)).performClick()

        waitFor("Episode 41")
        waitUntilGone("Episode 42")
        assertEquals(listOf(10L), runBlocking { container.localStore.all().map { it.itemId } })
    }

    @Test
    fun `back from an entry of a widget's list leads to the app's own list (design 10)`() {
        val starred = item(20, 2, title = "Starred elsewhere", pubDate = 2_000, starred = true, unread = false)
        loggedInWith("Episode 42", more = listOf(starred))
        launch(EntryIntents.open(context, 20, EntryList(StateFilter.STARRED, EntrySource.Feed(2))))

        waitFor("Starred elsewhere")
        Espresso.pressBack()

        // The app's list, all unread, and not the widget's starred one.
        waitFor("Episode 42")
        waitUntilGone("Starred elsewhere")
        assertEquals(EntryList.DEFAULT, app.settings.settings.value.appList)
    }

    @Test
    fun `the widget's header shows its list in the app and remembers it (Open the list from the header)`() {
        val starred = item(20, 2, title = "Starred elsewhere", pubDate = 2_000, starred = true, unread = false)
        loggedInWith("Episode 42", more = listOf(starred))
        val list = EntryList(StateFilter.STARRED, EntrySource.Feed(2))
        launch(EntryIntents.showList(context, list))

        waitFor("Starred elsewhere")
        compose.onNodeWithText("Episode 42").assertDoesNotExist()
        assertEquals(list, app.settings.settings.value.appList)
    }

    @Test
    fun `the widget's header leaves an open entry for the list`() {
        loggedInWith("Episode 42", "Episode 41")
        val entry = EntryIntents.open(context, 11, EntryList.DEFAULT)
        val controller = Robolectric.buildActivity(MainActivity::class.java, entry).setup()
        val back = hasContentDescription(string(R.string.action_back))
        try {
            compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(back).fetchSemanticsNodes().isNotEmpty() }

            controller.newIntent(EntryIntents.showList(context, EntryList(StateFilter.READ)))

            compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(back).fetchSemanticsNodes().isEmpty() }
            // Episode 41 was read when it was opened, so the read list shows it, and only it.
            waitFor("Episode 41")
            compose.onNodeWithText("Episode 42").assertDoesNotExist()
            assertEquals(EntryList(StateFilter.READ), app.settings.settings.value.appList)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `an entry tapped in the widget while the app is open opens too`() {
        loggedInWith("Episode 42", "Episode 41")
        // Robolectric's controller delivers the new intent as the system does: paused, new intent, resumed.
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            waitFor("Episode 42")

            controller.newIntent(EntryIntents.open(context, 11, EntryList.DEFAULT))

            waitFor("Example Comic")
            compose.onNodeWithText("Episode 41").assertExists()
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `a widget entry that is gone opens the list with a message (Entry no longer available)`() {
        loggedInWith("Episode 42")
        launch(EntryIntents.open(context, 99, EntryList.DEFAULT))

        waitFor(string(R.string.entry_missing))
        compose.onNodeWithText("Episode 42").assertExists()
    }

    @Test
    fun `a widget tap without an account opens the login (Not logged in)`() {
        launch(EntryIntents.open(context, 10, EntryList.DEFAULT))
        waitFor(string(R.string.login_title))
    }

    @Test
    fun `after a completed login the entry list is shown (Login completed in browser)`() {
        launch()
        waitFor(string(R.string.login_title))
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("cloud.example.org")
        compose.onNodeWithText(string(R.string.login_connect)).performClick()
        waitFor(string(R.string.login_waiting))
        val browser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, browser.action)
        assertEquals(de.drehtuer.nextrss.domain.login.FakeLoginFlowService.START.loginUrl, browser.dataString)

        app.loginService.pollResults.addLast(PollResult.Granted(TestApplication.CREDENTIALS))
        scenario!!.moveToState(Lifecycle.State.STARTED)
        scenario!!.moveToState(Lifecycle.State.RESUMED)

        waitFor(string(R.string.entries_empty))
        assertEquals(AccountState.LoggedIn(TestApplication.CREDENTIALS), container.account.state.value)
    }

    @Test
    fun `logging out returns to the login (User logs out while online)`() {
        loggedInWith("Episode 42")
        launch()
        waitFor("Episode 42")
        compose.onNodeWithContentDescription(string(R.string.settings_title)).performClick()
        compose.onNodeWithText(string(R.string.settings_logout)).performClick()
        compose.onNode(hasText(string(R.string.settings_logout_confirm)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(string(R.string.login_title))
        awaitValue(container.account.state) { it == AccountState.LoggedOut }
    }

    @Test
    fun `rejected credentials lead to a login for the same server (App password revoked)`() {
        loggedInWith("Episode 42")
        app.server.failure = ServiceError.Authentication
        launch()
        waitFor("Episode 42")
        runBlocking { container.sync() }

        waitFor(string(R.string.entries_reconnect))
        compose.onNodeWithText(string(R.string.entries_reconnect)).performClick()

        waitFor(string(R.string.login_title))
        compose.onNodeWithText("cloud.example.org").assertExists() // after the fixed https:// prefix
    }

    // Phase 2: choosing the list.

    @Test
    fun `a folder and filter chosen in the list are shown again after a restart (Reopening the app)`() {
        val comic = item(20, 3, title = "Starred comic", pubDate = 2_000, starred = true, unread = false)
        loggedInWith("Episode 42")
        runBlocking {
            container.localStore.apply(
                SyncPlan(
                    listOf(feed(3, "Comic Feed", folderId = 5)),
                    itemsToUpsert = listOf(comic),
                    foldersToUpsert = listOf(de.drehtuer.nextrss.domain.entry.TestData.folder(5, "Comics")),
                ),
            )
        }
        launch()
        waitFor("Episode 42")

        compose.onNodeWithContentDescription(string(R.string.entries_open_drawer)).performClick()
        compose.onNode(hasText("Comics") and androidx.compose.ui.test.hasTestTag(EntryListTags.SOURCE)).performClick()
        compose.onNodeWithText(string(R.string.entries_filter_starred)).performClick()
        waitFor("Starred comic")
        waitUntilGone("Episode 42")

        scenario!!.close()
        launch()

        waitFor("Starred comic")
        // The title; the drawer's row is in the tree too, off screen.
        compose.onNode(hasText("Comics") and !androidx.compose.ui.test.hasTestTag(EntryListTags.SOURCE)).assertExists()
        compose.onNodeWithText("Episode 42").assertDoesNotExist()
        assertEquals(EntryList(StateFilter.STARRED, EntrySource.Folder(5)), app.settings.settings.value.appList)
    }

    @Test
    fun `swiped entries are read and back leads to the list they were opened from (Back after swiping)`() {
        loggedInWith("Episode 42", "Episode 41", "Episode 40")
        launch()
        waitFor("Episode 42")

        compose.onNodeWithText("Episode 42").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag(EntryTags.PAGER)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(EntryTags.PAGER).performTouchInput { swipeLeft() }
        waitFor("Episode 41")
        Espresso.pressBack()

        waitFor("Episode 40")
        waitUntilGone("Episode 42")
        waitUntilGone("Episode 41")
        assertEquals(setOf(10L, 11L), runBlocking { container.localStore.all().map { it.itemId }.toSet() })
    }

    private fun openEntry(title: String) {
        compose.onNodeWithText(title).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(
                hasContentDescription(string(R.string.entry_more_actions)),
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Marks the shown entry unread with the top bar's button once it is shown as read. */
    private fun markUnreadInBar() {
        val button = hasContentDescription(string(R.string.entry_mark_unread))
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(button and androidx.compose.ui.test.isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(button).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(button and androidx.compose.ui.test.isNotEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `an entry starred in the entry view appears in the Starred list (Star an entry)`() {
        loggedInWith("Episode 42", "Episode 41")
        launch()
        waitFor("Episode 42")
        openEntry("Episode 42")

        compose.onNodeWithContentDescription(string(R.string.entry_star)).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasContentDescription(string(R.string.entry_star)) and androidx.compose.ui.test.isOn())
                .fetchSemanticsNodes().isNotEmpty()
        }
        Espresso.pressBack()
        compose.onNodeWithText(string(R.string.entries_filter_starred)).performClick()

        waitFor("Episode 42")
        compose.onNodeWithText("Episode 41").assertDoesNotExist()
    }

    @Test
    fun `an entry marked unread is listed as unread after going back (Mark unread and go back)`() {
        loggedInWith("Episode 42", "Episode 41")
        launch()
        waitFor("Episode 42")
        openEntry("Episode 42")

        markUnreadInBar()
        Espresso.pressBack()

        waitFor("Episode 41")
        waitFor("Episode 42")
        assertEquals(
            listOf(10L, 11L),
            runBlocking { container.localStore.entryIds(EntryList.DEFAULT) },
        )
    }

    @Test
    fun `a read entry marked unread leaves the Read list (Returning from an entry marked unread)`() {
        val read = item(20, 2, title = "Read before", pubDate = 2_000, unread = false)
        loggedInWith("Episode 42", more = listOf(read))
        runBlocking { container.showList(EntryList(StateFilter.READ)) }
        launch()
        waitFor("Read before")
        openEntry("Read before")

        markUnreadInBar()
        Espresso.pressBack()

        waitFor(string(R.string.entries_empty_read))
        compose.onNodeWithText("Read before").assertDoesNotExist()
    }

    // Phase 2: immersive mode.

    private fun systemBarsRequested(): Boolean {
        var requested = 0
        scenario!!.onActivity {
            requested = org.robolectric.util.ReflectionHelpers.callInstanceMethod(
                it.window.insetsController!!,
                "getRequestedVisibleTypes",
            )
        }
        val bars = android.view.WindowInsets.Type.systemBars()
        return requested and bars == bars
    }

    @Test
    fun `immersive mode turned on stays on for the next entry and after a restart, and back restores the bars`() {
        loggedInWith("Episode 42", "Episode 41", "Episode 40")
        launch()
        waitFor("Episode 42")
        openEntry("Episode 42")

        compose.onNodeWithContentDescription(string(R.string.entry_more_actions)).performClick()
        compose.onNode(
            hasText(string(R.string.entry_immersive)) and androidx.compose.ui.test.hasClickAction(),
        ).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasContentDescription(string(R.string.action_back))).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(false, systemBarsRequested())
        assertEquals(true, app.settings.settings.value.immersive)

        // Next entry in immersive mode.
        compose.onNodeWithTag(EntryTags.PAGER).performTouchInput { swipeLeft() }
        waitFor("Episode 41")
        compose.onNodeWithContentDescription(string(R.string.action_back)).assertDoesNotExist()

        // Back restores the bars.
        Espresso.pressBack()
        waitFor(string(R.string.entries_filter_unread))
        assertEquals(true, systemBarsRequested())

        // App restarted.
        scenario!!.close()
        launch()
        waitFor("Episode 40")
        compose.onNodeWithText("Episode 40").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag(EntryTags.PAGER)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(string(R.string.action_back)).assertDoesNotExist()
        assertEquals(false, systemBarsRequested())
    }

    @Test
    fun `nothing is shown before the text size is read, then the app in that size (App restarted)`() {
        app.settings.settings.value = ReaderSettings(appTextSize = UiTextSize.P130)
        val gate = CompletableDeferred<Unit>().also { app.gatedSettings.gate = it }
        launch()
        awaitValue(container.account.state) { it == AccountState.LoggedOut }
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.login_title)).assertDoesNotExist()

        gate.complete(Unit)

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(string(R.string.login_title))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(24f * 1.3f, compose.onNodeWithText(string(R.string.login_title)).fontSize().value, 0.01f)
    }
}
