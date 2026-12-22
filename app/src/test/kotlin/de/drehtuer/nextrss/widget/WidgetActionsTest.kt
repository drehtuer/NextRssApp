package de.drehtuer.nextrss.widget

import androidx.glance.GlanceId
import androidx.glance.action.actionParametersOf
import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.sync.SyncController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetActionsTest {
    private val app = TestApplication.current
    private val container = app.container
    private val glanceId = object : GlanceId {}

    private fun syncWork() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.SYNC).get()

    @Test
    fun `the refresh button enqueues the unique sync, once while it runs (Refresh pressed twice)`() =
        runBlocking<Unit> {
            container.account.loggedIn(TestApplication.CREDENTIALS)
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>().also { app.news.gate = it }

            RefreshAction().onAction(app, glanceId, actionParametersOf())
            awaitTrue { syncWork().singleOrNull()?.state == androidx.work.WorkInfo.State.RUNNING }
            RefreshAction().onAction(app, glanceId, actionParametersOf())

            assertEquals(1, syncWork().size)
            gate.complete(Unit)
        }

    @Test
    fun `the widget is redrawn whenever what it shows changes, and only then`() = runBlocking {
        val states = MutableStateFlow<WidgetState>(WidgetState.Loading)
        val updates = java.util.concurrent.atomic.AtomicInteger()
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { WidgetUpdates.run(states) { updates.incrementAndGet() } }

        awaitTrue { updates.get() == 1 }
        states.value = WidgetState.LoggedOut
        awaitTrue { updates.get() == 2 }
        states.value = WidgetState.LoggedOut
        states.value =
            WidgetState.Entries(EntryList.DEFAULT, ListTitle.AllFeeds, emptyList(), refreshing = false, failed = false)
        awaitTrue { updates.get() == 3 }
        scope.cancel()
    }

    @Test
    fun `marking an entry read and a sync change what the widget shows (Entry read in the app)`() = runBlocking {
        container.account.loggedIn(TestApplication.CREDENTIALS)
        container.localStore.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1), item(11, 1))))
        val seen = mutableListOf<WidgetState>()
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { WidgetUpdates.run(container.widgetState) { } }
        scope.launch { container.widgetState.collect { synchronized(seen) { seen += it } } }
        awaitTrue { synchronized(seen) { seen.any { it is WidgetState.Entries && it.entries.size == 2 } } }

        container.markRead(10)

        awaitTrue {
            synchronized(seen) {
                seen.any {
                    it is WidgetState.Entries &&
                        it.entries.map { e -> e.itemId } == listOf(11L)
                }
            }
        }
        scope.cancel()
    }
}
