package de.drehtuer.nextrss.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.sync.SyncResult

/** Runs one sync of :domain's SyncEngine; a failure ends the work with its [ServiceError] for the status. */
class SyncWorker(context: Context, params: WorkerParameters, private val sync: suspend () -> SyncResult) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (val result = sync()) {
        SyncResult.Success -> Result.success()
        // Syncs are started by the user, so a failure is reported instead of retried.
        is SyncResult.Failure -> Result.failure(SyncFailureData.of(result.error))
    }
}

/** Delivers the queued state changes (read, unread, star, unstar); retried while the server cannot be reached. */
class PushChangesWorker(
    context: Context,
    params: WorkerParameters,
    private val deliver: suspend () -> ServiceResult<Unit>,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (val result = deliver()) {
        is ServiceResult.Success -> Result.success()
        is ServiceResult.Failure -> if (result.error == ServiceError.Connectivity) Result.retry() else Result.failure()
    }
}

/**
 * Creates the workers with their dependencies from the [AppContainer]. A request that the MVP build queued for its
 * read-mark worker, which no longer exists, runs as a [PushChangesWorker] (design.md §3).
 */
class NextRssWorkerFactory(private val container: () -> AppContainer) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        SyncWorker::class.java.name -> SyncWorker(appContext, workerParameters) { container().sync() }
        PushChangesWorker::class.java.name, LEGACY_PUSH_READS_WORKER ->
            PushChangesWorker(appContext, workerParameters) { container().deliverChanges() }
        else -> null
    }

    companion object {
        /** The class name of the MVP's read-mark worker, which WorkManager may still hold queued requests for. */
        const val LEGACY_PUSH_READS_WORKER = "de.drehtuer.nextrss.sync.PushReadsWorker"
    }
}

/** A [ServiceError] in the output data of a failed sync. */
internal object SyncFailureData {
    private const val KEY = "error"
    private const val CONNECTIVITY = "connectivity"
    private const val AUTHENTICATION = "authentication"
    private const val SERVER = "server"
    private const val STATUS = "status"

    fun of(error: ServiceError): Data = when (error) {
        ServiceError.Connectivity -> workDataOf(KEY to CONNECTIVITY)
        ServiceError.Authentication -> workDataOf(KEY to AUTHENTICATION)
        is ServiceError.Server -> workDataOf(KEY to SERVER, STATUS to (error.status ?: NO_STATUS))
    }

    /** Anything unreadable counts as a server error, the least specific one. */
    fun error(data: Data): ServiceError = when (data.getString(KEY)) {
        CONNECTIVITY -> ServiceError.Connectivity
        AUTHENTICATION -> ServiceError.Authentication
        else -> ServiceError.Server(data.getInt(STATUS, NO_STATUS).takeIf { it != NO_STATUS })
    }

    private const val NO_STATUS = -1
}
