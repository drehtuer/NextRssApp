package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.EntryStore
import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult

sealed interface SyncResult {
    data object Success : SyncResult

    data class Failure(val error: ServiceError) : SyncResult
}

/**
 * One sync (design.md §7): deliver the queued read-marks, then fetch feeds and unread items and apply the
 * [reconcile]d plan. Any failure stops the sync and leaves the local entries as they were; if delivering the
 * read-marks fails, nothing is fetched, so locally read entries cannot come back as unread.
 */
class SyncEngine(
    private val delivery: ReadMarkDelivery,
    private val news: NewsService,
    private val entries: EntryStore,
    private val pending: PendingOpStore,
    private val onAuthenticationFailure: () -> Unit,
) {
    suspend fun sync(): SyncResult {
        val result = run()
        if (result is SyncResult.Failure && result.error == ServiceError.Authentication) onAuthenticationFailure()
        return result
    }

    private suspend fun run(): SyncResult {
        delivery.deliver().onFailure { return it }
        val feeds = news.feeds().valueOr { return it }
        val items = news.unreadItems().valueOr { return it }
        val plan = reconcile(feeds, items, entries.feedIds(), entries.itemIds(), pending.pendingItemIds())
        entries.apply(plan)
        return SyncResult.Success
    }

    private inline fun <T> ServiceResult<T>.valueOr(fail: (SyncResult.Failure) -> Nothing): T = when (this) {
        is ServiceResult.Success -> value
        is ServiceResult.Failure -> fail(SyncResult.Failure(error))
    }

    private inline fun ServiceResult<Unit>.onFailure(fail: (SyncResult.Failure) -> Nothing) {
        if (this is ServiceResult.Failure) fail(SyncResult.Failure(error))
    }
}
