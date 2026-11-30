package de.drehtuer.nextrss.sync

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import de.drehtuer.nextrss.domain.sync.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Starts syncs and read-mark deliveries as unique work and reports the sync status from WorkManager, so the app and the
 * widget see the same sync wherever it was started (design.md §7, feed-sync "Single sync at a time").
 */
class SyncController(private val workManager: WorkManager) {
    /** The status of the latest sync; what the entry list and the widget show. */
    val status: Flow<SyncStatus> = workManager.getWorkInfosForUniqueWorkFlow(SYNC)
        .map { infos -> infos.lastOrNull().toSyncStatus() }
        .distinctUntilChanged()

    /** Starts a sync unless one is already requested or running, which then serves this request too. */
    fun requestSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(SYNC, ExistingWorkPolicy.KEEP, request)
    }

    /** Delivers the queued read-marks as soon as there is a network (feed-sync "Read-mark delivery on open"). */
    fun requestReadMarkPush() {
        val request = OneTimeWorkRequestBuilder<PushReadsWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(PUSH_READS, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Cancels all work and forgets finished work, e.g. the failure of the last sync, on logout. */
    fun clear() {
        workManager.cancelUniqueWork(SYNC)
        workManager.cancelUniqueWork(PUSH_READS)
        workManager.pruneWork()
    }

    companion object {
        const val SYNC = "sync"
        const val PUSH_READS = "push-reads"
    }
}

/** A requested sync counts as running, so pull-to-refresh shows progress at once. */
internal fun WorkInfo?.toSyncStatus(): SyncStatus = when (this?.state) {
    null, WorkInfo.State.SUCCEEDED, WorkInfo.State.CANCELLED -> SyncStatus.Idle
    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> SyncStatus.Running
    WorkInfo.State.FAILED -> SyncStatus.Failed(SyncFailureData.error(outputData))
}
