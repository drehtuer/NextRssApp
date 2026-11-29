package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.service.ServiceResult

/** A scripted [ReadMarkDelivery]: [pending] read-marks, delivered with [result]. */
class FakeReadMarkDelivery(var pending: Int = 0, var result: ServiceResult<Unit> = ServiceResult.Success(Unit)) :
    ReadMarkDelivery {
    var deliveries = 0
        private set

    override suspend fun pendingCount(): Int = pending

    override suspend fun deliver(): ServiceResult<Unit> {
        deliveries++
        if (result is ServiceResult.Success) pending = 0
        return result
    }
}
