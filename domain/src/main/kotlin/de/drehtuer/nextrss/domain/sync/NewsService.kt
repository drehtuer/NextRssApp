package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.service.ServiceResult

/** The Nextcloud News API, authenticated with the stored credentials. */
interface NewsService {
    suspend fun feeds(): ServiceResult<List<Feed>>

    /** Every unread item of every feed. */
    suspend fun unreadItems(): ServiceResult<List<Item>>

    suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit>
}
