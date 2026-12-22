package de.drehtuer.nextrss.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Stands in for the MVP's read-mark worker, which only exists as a class name in WorkManager's database after the
 * update, so a test can queue a request under that name. WorkManager would only create this class itself if
 * [NextRssWorkerFactory] did not map the name, and then the work fails.
 */
class PushReadsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.failure()
}
