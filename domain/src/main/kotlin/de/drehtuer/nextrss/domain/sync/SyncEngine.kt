package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.EntryStore
import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.SettingsStore
import de.drehtuer.nextrss.domain.settings.resolveLists
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncResult {
    data object Success : SyncResult

    data class Failure(val error: ServiceError) : SyncResult
}

/**
 * One sync: deliver the queued state changes, then download folders, feeds, and the unread, recent and starred items,
 * apply the [reconcile]d plan, and finally [resolveLists] so no stored list points at a folder or feed that is gone.
 * Any failure stops the sync and leaves the local entries and settings as they were; if delivering the changes fails,
 * nothing is downloaded, so changes made on the device cannot be undone by the download.
 *
 * It is also the [StateChangeDelivery] of the app: a sync and a delivery never run at the same time. A change made
 * while a sync downloads would otherwise be delivered and leave the queue, and the sync would then overwrite it with
 * the older state it had downloaded.
 */
class SyncEngine(
    private val delivery: StateChangeDelivery,
    private val news: NewsService,
    private val entries: EntryStore,
    private val pending: PendingOpStore,
    private val settings: SettingsStore,
    private val onAuthenticationFailure: () -> Unit,
) : StateChangeDelivery by delivery {
    private val exclusive = Mutex()

    /** Delivers the queued changes on their own; during a sync, after it. */
    override suspend fun deliver(): ServiceResult<Unit> = exclusive.withLock { delivery.deliver() }

    suspend fun sync(): SyncResult {
        val result = exclusive.withLock { run() }
        if (result is SyncResult.Failure && result.error == ServiceError.Authentication) onAuthenticationFailure()
        return result
    }

    private suspend fun run(): SyncResult {
        delivery.deliver().onFailure { return it }
        val server = ServerSnapshot(
            folders = news.folders().valueOr { return it },
            feeds = news.feeds().valueOr { return it },
            unreadItems = news.unreadItems().valueOr { return it },
            recentItems = news.recentItems(RECENT_ITEM_COUNT).valueOr { return it },
            starredItems = news.starredItems().valueOr { return it },
        )
        // A change queued after the queue was read may have been overwritten; applying the plan again restores it.
        do {
            val local = localSnapshot()
            entries.apply(reconcile(server, local))
        } while (pending.all() != local.pendingOps)
        settings.update { resolveLists(it, server.folders, server.feeds) }
        return SyncResult.Success
    }

    private suspend fun localSnapshot() = LocalSnapshot(
        folderIds = entries.folders().first().mapTo(mutableSetOf()) { it.id },
        feedIds = entries.feeds().first().mapTo(mutableSetOf()) { it.id },
        itemIds = entries.itemIds(),
        pendingOps = pending.all(),
    )

    private inline fun <T> ServiceResult<T>.valueOr(fail: (SyncResult.Failure) -> Nothing): T = when (this) {
        is ServiceResult.Success -> value
        is ServiceResult.Failure -> fail(SyncResult.Failure(error))
    }

    private inline fun ServiceResult<Unit>.onFailure(fail: (SyncResult.Failure) -> Nothing) {
        if (this is ServiceResult.Failure) fail(SyncResult.Failure(error))
    }
}
