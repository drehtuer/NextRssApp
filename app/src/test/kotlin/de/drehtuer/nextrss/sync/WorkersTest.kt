package de.drehtuer.nextrss.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.SyncResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private inline fun <reified W : ListenableWorker> worker(crossinline create: (Context, WorkerParameters) -> W): W =
        TestListenableWorkerBuilder<W>(context).setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ) = create(appContext, workerParameters)
        }).build()

    private fun syncWith(result: SyncResult) = runBlocking { worker { c, p -> SyncWorker(c, p) { result } }.doWork() }

    private fun pushWith(result: ServiceResult<Unit>) = runBlocking {
        worker { c, p -> PushChangesWorker(c, p) { result } }.doWork()
    }

    @Test
    fun `a successful sync is successful work`() {
        assertEquals(Result.success(), syncWith(SyncResult.Success))
    }

    @Test
    fun `a failed sync fails with its error, and is not retried`() {
        for (error in listOf(
            ServiceError.Connectivity,
            ServiceError.Authentication,
            ServiceError.Server(503),
            ServiceError.Server(null),
        )) {
            val result = syncWith(SyncResult.Failure(error))
            assertTrue(result is Result.Failure)
            assertEquals(error, SyncFailureData.error(result.outputData))
        }
    }

    @Test
    fun `delivered state changes are successful work`() {
        assertEquals(Result.success(), pushWith(ServiceResult.Success(Unit)))
    }

    @Test
    fun `state changes are retried while the server cannot be reached (feed-sync Server unreachable during sync)`() {
        assertEquals(Result.retry(), pushWith(ServiceResult.Failure(ServiceError.Connectivity)))
    }

    @Test
    fun `state changes the server refuses are not retried, they stay queued for the next sync`() {
        assertEquals(Result.failure(), pushWith(ServiceResult.Failure(ServiceError.Authentication)))
        assertEquals(Result.failure(), pushWith(ServiceResult.Failure(ServiceError.Server(500))))
    }

    @Test
    fun `the factory creates the app's workers from the container and nothing else`() {
        val factory = NextRssWorkerFactory { TestApplication.current.container }
        val sync = TestListenableWorkerBuilder<SyncWorker>(context).setWorkerFactory(factory).build()
        val push = TestListenableWorkerBuilder<PushChangesWorker>(context).setWorkerFactory(factory).build()
        runBlocking {
            TestApplication.current.container.loadAccount()
            assertEquals(Result.success(), sync.doWork())
            assertEquals(TestApplication.SYNC_REQUESTS, TestApplication.current.server.requests)
            // Nothing is queued, so delivering succeeds without a request.
            assertEquals(Result.success(), push.doWork())
            assertEquals(TestApplication.SYNC_REQUESTS, TestApplication.current.server.requests)
        }
        assertNull(factory.createWorker(context, "some.other.Worker", workerParameters()))
    }

    @Test
    fun `the factory runs the MVP's read-mark worker as the push of state changes`() {
        val factory = NextRssWorkerFactory { TestApplication.current.container }
        val legacy = factory.createWorker(context, NextRssWorkerFactory.LEGACY_PUSH_READS_WORKER, workerParameters())
        assertTrue(legacy is PushChangesWorker)
        assertEquals("de.drehtuer.nextrss.sync.PushReadsWorker", NextRssWorkerFactory.LEGACY_PUSH_READS_WORKER)
    }

    @Test
    fun `unreadable failure data counts as a server error without status`() {
        assertEquals(ServiceError.Server(null), SyncFailureData.error(workDataOf()))
        assertEquals(ServiceError.Server(null), SyncFailureData.error(workDataOf("error" to "something new")))
    }

    private fun workerParameters(): WorkerParameters {
        var captured: WorkerParameters? = null
        TestListenableWorkerBuilder<SyncWorker>(context).setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker {
                captured = workerParameters
                return SyncWorker(appContext, workerParameters) { SyncResult.Success }
            }
        }).build()
        return captured!!
    }
}
