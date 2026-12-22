package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.service.ServiceResult

/** How many of the newest items of all feeds, read or not, each sync keeps (feed-sync "Entry sync"). */
const val RECENT_ITEM_COUNT = 200

/** The Nextcloud News API, with the stored credentials. Items keep the server's read and starred state. */
interface NewsService {
    suspend fun folders(): ServiceResult<List<Folder>>

    suspend fun feeds(): ServiceResult<List<Feed>>

    /** Every unread item of every feed. */
    suspend fun unreadItems(): ServiceResult<List<Item>>

    /** The [limit] newest items of all feeds, read or not, in the server's order (newest id first). */
    suspend fun recentItems(limit: Int): ServiceResult<List<Item>>

    /** Every starred item, read or not. */
    suspend fun starredItems(): ServiceResult<List<Item>>

    suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit>

    suspend fun markUnread(itemIds: Collection<Long>): ServiceResult<Unit>

    suspend fun star(itemIds: Collection<Long>): ServiceResult<Unit>

    suspend fun unstar(itemIds: Collection<Long>): ServiceResult<Unit>
}
