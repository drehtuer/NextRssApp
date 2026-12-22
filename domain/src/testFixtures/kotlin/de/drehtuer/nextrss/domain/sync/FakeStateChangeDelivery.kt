package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.service.ServiceResult

/** A scripted [StateChangeDelivery]: [pending] changes, delivered with [result]. */
class FakeStateChangeDelivery(var pending: Int = 0, var result: ServiceResult<Unit> = ServiceResult.Success(Unit)) :
    StateChangeDelivery {
    var deliveries = 0
        private set

    override suspend fun pendingCount(): Int = pending

    override suspend fun deliver(): ServiceResult<Unit> {
        deliveries++
        if (result is ServiceResult.Success) pending = 0
        return result
    }
}
