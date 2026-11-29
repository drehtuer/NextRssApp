package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult

/** A Nextcloud News server in memory: [feeds] and [unread] items, and the read-marks it received. */
class FakeNewsService(
    var feeds: List<Feed> = emptyList(),
    var unread: List<Item> = emptyList(),
) : NewsService {
    /** When set, every request fails with this error. */
    var failure: ServiceError? = null

    /** When set, only marking read fails with this error. */
    var markReadFailure: ServiceError? = null

    val markedRead = mutableListOf<List<Long>>()
    val requests = mutableListOf<String>()

    override suspend fun feeds(): ServiceResult<List<Feed>> = respond("feeds") { feeds }

    override suspend fun unreadItems(): ServiceResult<List<Item>> = respond("items") { unread }

    override suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit> {
        requests += "read"
        val error = failure ?: markReadFailure
        if (error != null) return ServiceResult.Failure(error)
        markedRead += itemIds.toList()
        unread = unread.filter { it.id !in itemIds }
        return ServiceResult.Success(Unit)
    }

    private fun <T> respond(name: String, value: () -> T): ServiceResult<T> {
        requests += name
        return failure?.let { ServiceResult.Failure(it) } ?: ServiceResult.Success(value())
    }
}
