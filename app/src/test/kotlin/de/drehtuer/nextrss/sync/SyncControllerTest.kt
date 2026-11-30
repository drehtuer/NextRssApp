package de.drehtuer.nextrss.sync

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.sync.SyncStatus
import java.util.UUID
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncControllerTest {
    private val app = TestApplication.current
    private val container = app.container
    private val controller = container.syncController
    private val workManager = WorkManager.getInstance(app)

    private fun infos(name: String) = workManager.getWorkInfosForUniqueWork(name).get()

    private fun loggedIn() = runBlocking { container.account.loggedIn(TestApplication.CREDENTIALS) }

    @Test
    fun `a sync requested while one runs does not start a second one (feed-sync Refresh pressed twice)`() {
        loggedIn()
        app.server.feeds = listOf(feed(1))
        val gate = CompletableDeferred<Unit>().also { app.news.gate = it }

        controller.requestSync()
        awaitTrue { infos(SyncController.SYNC).single().state == WorkInfo.State.RUNNING }
        controller.requestSync()

        assertEquals(1, infos(SyncController.SYNC).size)
        gate.complete(Unit)
        awaitTrue { infos(SyncController.SYNC).single().state == WorkInfo.State.SUCCEEDED }
        assertEquals(listOf("feeds", "items"), app.server.requests)
    }

    @Test
    fun `a sync requested after the last one finished runs again`() {
        loggedIn()
        controller.requestSync()
        awaitTrue { infos(SyncController.SYNC).single().state == WorkInfo.State.SUCCEEDED }
        controller.requestSync()
        awaitTrue { app.server.requests == listOf("feeds", "items", "feeds", "items") }
    }

    @Test
    fun `the app and the widget observe the same sync (feed-sync Refresh pressed twice)`() = runBlocking {
        loggedIn()
        val gate = CompletableDeferred<Unit>().also { app.news.gate = it }
        val app1 = async { controller.status.take(3).toList() }
        val widget = async { container.syncController.status.take(3).toList() }
        awaitValue(controller.status) { it == SyncStatus.Idle }

        controller.requestSync()
        awaitValue(controller.status) { it == SyncStatus.Running }
        gate.complete(Unit)

        val expected = listOf(SyncStatus.Idle, SyncStatus.Running, SyncStatus.Idle)
        assertEquals(expected, app1.await())
        assertEquals(expected, widget.await())
    }

    @Test
    fun `a failed sync is reported with its error until the next sync (feed-sync No network)`() {
        loggedIn()
        app.server.failure = ServiceError.Connectivity
        controller.requestSync()
        assertEquals(SyncStatus.Failed(ServiceError.Connectivity), awaitValue(controller.status) { it is SyncStatus.Failed })

        app.server.failure = null
        controller.requestSync()
        awaitValue(controller.status) { it == SyncStatus.Idle }
    }

    @Test
    fun `read-marks wait for the network, then are delivered (feed-sync Entry opened while online)`() = runBlocking {
        loggedIn()
        container.localStore.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1))))

        container.markRead(10)

        val push = infos(SyncController.PUSH_READS).single()
        assertEquals(WorkInfo.State.ENQUEUED, push.state)
        assertEquals(emptyList(), app.server.markedRead)

        WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(push.id)

        awaitTrue { infos(SyncController.PUSH_READS).single().state == WorkInfo.State.SUCCEEDED }
        assertEquals(listOf(listOf(10L)), app.server.markedRead)
    }

    @Test
    fun `clearing cancels and forgets all work`() {
        controller.requestReadMarkPush()
        controller.requestSync()
        awaitTrue { infos(SyncController.SYNC).single().state.isFinished }

        controller.clear()

        awaitTrue { infos(SyncController.SYNC).isEmpty() && infos(SyncController.PUSH_READS).isEmpty() }
        assertEquals(SyncStatus.Idle, awaitValue(controller.status) { true })
    }

    @Test
    fun `each work state maps to a sync status`() {
        fun status(state: WorkInfo.State, output: Data = Data.EMPTY) = WorkInfo(UUID.randomUUID(), state, emptySet(), output).toSyncStatus()
        assertEquals(SyncStatus.Idle, null.toSyncStatus())
        assertEquals(SyncStatus.Running, status(WorkInfo.State.ENQUEUED))
        assertEquals(SyncStatus.Running, status(WorkInfo.State.RUNNING))
        assertEquals(SyncStatus.Running, status(WorkInfo.State.BLOCKED))
        assertEquals(SyncStatus.Idle, status(WorkInfo.State.SUCCEEDED))
        assertEquals(SyncStatus.Idle, status(WorkInfo.State.CANCELLED))
        assertEquals(
            SyncStatus.Failed(ServiceError.Server(502)),
            status(WorkInfo.State.FAILED, SyncFailureData.of(ServiceError.Server(502))),
        )
    }
}
