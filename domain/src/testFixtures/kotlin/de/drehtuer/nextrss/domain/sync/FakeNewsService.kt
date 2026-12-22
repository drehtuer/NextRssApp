package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult

/** A state change request the [FakeNewsService] received. */
data class StateRequest(val change: StateChange, val itemIds: List<Long>)

/**
 * A Nextcloud News server in memory: its [folders], [feeds] and [items] with their read and starred state, which the
 * state change requests update. Every request is logged in [requests] by name: `folders`, `feeds`, `items/unread`,
 * `items/recent`, `items/starred`, `read`, `unread`, `star`, `unstar`.
 */
class FakeNewsService(
    var folders: List<Folder> = emptyList(),
    var feeds: List<Feed> = emptyList(),
    var items: List<Item> = emptyList(),
) : NewsService {
    /** When set, every request fails with this error. */
    var failure: ServiceError? = null

    /** Requests, by name, that fail with the given error. */
    val failures = mutableMapOf<String, ServiceError>()

    /** Runs when a request arrives, before it is answered; for changes made while a request is under way. */
    var onRequest: suspend (String) -> Unit = {}

    val requests = mutableListOf<String>()
    val stateRequests = mutableListOf<StateRequest>()

    /** The limits [recentItems] was called with. */
    val recentLimits = mutableListOf<Int>()

    override suspend fun folders(): ServiceResult<List<Folder>> = respond("folders") { folders }

    override suspend fun feeds(): ServiceResult<List<Feed>> = respond("feeds") { feeds }

    override suspend fun unreadItems(): ServiceResult<List<Item>> = respond("items/unread") {
        items.filter { it.unread }
    }

    override suspend fun recentItems(limit: Int): ServiceResult<List<Item>> {
        recentLimits += limit
        return respond("items/recent") { items.sortedByDescending { it.id }.take(limit) }
    }

    override suspend fun starredItems(): ServiceResult<List<Item>> = respond("items/starred") {
        items.filter { it.starred }
    }

    override suspend fun markRead(itemIds: Collection<Long>) = change(StateChange.READ, itemIds) {
        it.copy(unread = false)
    }

    override suspend fun markUnread(itemIds: Collection<Long>) = change(StateChange.UNREAD, itemIds) {
        it.copy(unread = true)
    }

    override suspend fun star(itemIds: Collection<Long>) = change(StateChange.STAR, itemIds) { it.copy(starred = true) }

    override suspend fun unstar(itemIds: Collection<Long>) = change(StateChange.UNSTAR, itemIds) {
        it.copy(starred = false)
    }

    private suspend fun change(
        change: StateChange,
        itemIds: Collection<Long>,
        update: (Item) -> Item,
    ): ServiceResult<Unit> = respond(change.name.lowercase()) {
        stateRequests += StateRequest(change, itemIds.toList())
        items = items.map { if (it.id in itemIds) update(it) else it }
    }

    private suspend fun <T> respond(name: String, value: () -> T): ServiceResult<T> {
        requests += name
        onRequest(name)
        val error = failure ?: failures[name]
        return if (error != null) ServiceResult.Failure(error) else ServiceResult.Success(value())
    }
}
