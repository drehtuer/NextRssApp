package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.service.ServiceResult

/** Sends the read-marks queued on the device to the server (feed-sync "Read-mark queue"). */
interface ReadMarkDelivery {
    /** How many read-marks are still waiting to be delivered. */
    suspend fun pendingCount(): Int

    /** Delivers every queued read-mark; succeeds without a request when nothing is queued. */
    suspend fun deliver(): ServiceResult<Unit>
}
