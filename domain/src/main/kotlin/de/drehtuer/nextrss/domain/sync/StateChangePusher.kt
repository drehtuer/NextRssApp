package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.PendingOpStore
import de.drehtuer.nextrss.domain.service.ServiceResult

/** The four requests that deliver state changes, in the order they are sent (design.md §3). */
enum class StateChange { READ, UNREAD, STAR, UNSTAR }

/** The request that delivers this op. */
val PendingOp.change: StateChange
    get() = when (kind) {
        PendingOp.Kind.READ -> if (value) StateChange.READ else StateChange.UNREAD
        PendingOp.Kind.STARRED -> if (value) StateChange.STAR else StateChange.UNSTAR
    }

/**
 * Delivers queued state changes (feed-sync "State change queue", "State changes delivered first"): one request per
 * [StateChange] that has ops, in the order read, unread, star, unstar. After each confirmed request exactly the ops it
 * sent are removed, so an op queued meanwhile for the same item stays and goes out next time. The first failure stops
 * the delivery; what the server confirmed before is not sent again.
 */
class StateChangePusher(private val pending: PendingOpStore, private val news: NewsService) : StateChangeDelivery {
    override suspend fun pendingCount(): Int = pending.all().size

    override suspend fun deliver(): ServiceResult<Unit> {
        val byChange = pending.all().groupBy { it.change }
        for (change in StateChange.entries) {
            val ops = byChange[change] ?: continue
            val result = send(change, ops.map { it.itemId })
            if (result is ServiceResult.Failure) return result
            pending.remove(ops)
        }
        return ServiceResult.Success(Unit)
    }

    private suspend fun send(change: StateChange, itemIds: List<Long>): ServiceResult<Unit> = when (change) {
        StateChange.READ -> news.markRead(itemIds)
        StateChange.UNREAD -> news.markUnread(itemIds)
        StateChange.STAR -> news.star(itemIds)
        StateChange.UNSTAR -> news.unstar(itemIds)
    }
}
