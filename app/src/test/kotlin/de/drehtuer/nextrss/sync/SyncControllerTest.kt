package de.drehtuer.nextrss.sync

import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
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
import de.drehtuer.nextrss.domain.sync.StateChange
import de.drehtuer.nextrss.domain.sync.StateRequest
import de.drehtuer.nextrss.domain.sync.SyncStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        assertEquals(TestApplication.SYNC_REQUESTS, app.server.requests)
    }

    @Test
    fun `a sync requested after the last one finished runs again`() {
        loggedIn()
        controller.requestSync()
        awaitTrue { infos(SyncController.SYNC).single().state == WorkInfo.State.SUCCEEDED }
        controller.requestSync()
        awaitTrue { app.server.requests == TestApplication.SYNC_REQUESTS + TestApplication.SYNC_REQUESTS }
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
        val failed = awaitValue(controller.status) { it is SyncStatus.Failed }
        assertEquals(SyncStatus.Failed(ServiceError.Connectivity), failed)

        app.server.failure = null
        controller.requestSync()
        awaitValue(controller.status) { it == SyncStatus.Idle }
    }

    /** Lets the queued push run, as if the network were connected, and waits until it is done. */
    private fun runPush(name: String = SyncController.PUSH_CHANGES) {
        val push = infos(name).single()
        assertEquals(WorkInfo.State.ENQUEUED, push.state)
        WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(push.id)
        awaitTrue { infos(name).single().state == WorkInfo.State.SUCCEEDED }
    }

    private fun stored() = runBlocking {
        loggedIn()
        container.localStore.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1))))
    }

    @Test
    fun `a read waits for the network, then is delivered (feed-sync Entry opened while online)`() = runBlocking {
        stored()

        container.markRead(10)

        assertEquals(emptyList<StateRequest>(), app.server.stateRequests)
        runPush()
        assertEquals(listOf(StateRequest(StateChange.READ, listOf(10L))), app.server.stateRequests)
    }

    @Test
    fun `a star while online is delivered promptly (feed-sync Entry starred while online)`() = runBlocking {
        stored()

        container.setStarred(10, true)

        runPush()
        assertEquals(listOf(StateRequest(StateChange.STAR, listOf(10L))), app.server.stateRequests)
        assertEquals(emptyList<Any>(), container.localStore.all())
    }

    @Test
    fun `a read-mark request the MVP queued still runs after the update`() = runBlocking {
        stored()
        // What the MVP queued: its worker class under its unique name, and the READ that the migration kept.
        container.markRead(10)
        controller.clear()
        val request = OneTimeWorkRequestBuilder<PushReadsWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        workManager.enqueueUniqueWork(SyncController.LEGACY_PUSH_READS, ExistingWorkPolicy.APPEND_OR_REPLACE, request)

        runPush(SyncController.LEGACY_PUSH_READS)
        assertEquals(listOf(StateRequest(StateChange.READ, listOf(10L))), app.server.stateRequests)
    }

    @Test
    fun `clearing cancels and forgets all work`() {
        controller.requestPush()
        controller.requestSync()
        workManager.enqueueUniqueWork(
            SyncController.LEGACY_PUSH_READS,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<PushReadsWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .build(),
        )
        awaitTrue { infos(SyncController.SYNC).single().state.isFinished }

        controller.clear()

        awaitTrue {
            listOf(SyncController.SYNC, SyncController.PUSH_CHANGES, SyncController.LEGACY_PUSH_READS)
                .all { infos(it).isEmpty() }
        }
        assertEquals(SyncStatus.Idle, awaitValue(controller.status) { true })
    }

    @Test
    fun `each work state maps to a sync status`() {
        fun status(state: WorkInfo.State, output: Data = Data.EMPTY) =
            WorkInfo(java.util.UUID.randomUUID(), state, emptySet(), output).toSyncStatus()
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
