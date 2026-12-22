package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.service.ServiceResult

/** Sends the state changes queued on the device to the server (feed-sync "State change queue"). */
interface StateChangeDelivery {
    /** How many changes are still waiting to be delivered. */
    suspend fun pendingCount(): Int

    /** Delivers every queued change; succeeds without a request when nothing is queued. */
    suspend fun deliver(): ServiceResult<Unit>
}
