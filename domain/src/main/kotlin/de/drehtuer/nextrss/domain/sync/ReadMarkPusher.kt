package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.service.ServiceResult

/**
 * Delivers queued read-marks (feed-sync "Read-mark queue", "Read-marks delivered first"). Only the ops that were sent
 * are removed after the server confirmed them, so an op queued meanwhile is sent next time.
 */
class ReadMarkPusher(private val pending: PendingOpStore, private val news: NewsService) : ReadMarkDelivery {
    override suspend fun pendingCount(): Int = pending.all().size

    override suspend fun deliver(): ServiceResult<Unit> {
        val ops = pending.all()
        if (ops.isEmpty()) return ServiceResult.Success(Unit)
        val result = news.markRead(ops.map { it.itemId })
        if (result is ServiceResult.Success) pending.remove(ops)
        return result
    }
}
