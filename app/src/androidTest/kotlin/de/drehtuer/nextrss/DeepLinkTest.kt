package de.drehtuer.nextrss

import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.ui.EntryIntents
import de.drehtuer.nextrss.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The widget's entry intent on a real device: the entry opens on top of the entry list, so back leads to the list
 * (home-widget "Tap entry in widget", design.md §11). Uses the real Keystore and database, but no network.
 */
@RunWith(AndroidJUnit4::class)
class DeepLinkTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val container = context.container

    @Before
    fun storeAnEntry() = runBlocking {
        container.account.state.first { it != AccountState.Loading }
        container.account.loggedIn(Credentials("https://cloud.example.org", "reader", "app-password"))
        val feed = Feed(1, "Example Comic", "https://example.org/rss", null, null)
        fun item(id: Long, title: String) =
            Item(id, 1, title, null, null, 1_764_000_000 + id, "<p>Body of $title</p>", null, null, true, false)
        container.localStore.apply(
            SyncPlan(listOf(feed), itemsToUpsert = listOf(item(10, "Episode 42"), item(11, "Episode 41"))),
        )
    }

    @After
    fun logOutLocally() = runBlocking {
        container.logout(confirmed = true)
        Unit
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theWidgetIntentOpensTheEntryAndBackLeadsToTheList() {
        ActivityScenario.launch<MainActivity>(EntryIntents.open(context, 10, EntryList.DEFAULT)).use { scenario ->
            waitFor("Body of Episode 42")

            // Back goes through the activity's dispatcher, as a back gesture or key does once it reaches the app. An
            // injected key press would go to whichever window has focus, which on a cold start can still be the
            // previous app while the opening transition runs, and then the app never sees it.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            waitFor("Episode 41")
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasText("Episode 42")).fetchSemanticsNodes().isEmpty()
            }
        }
    }
}
