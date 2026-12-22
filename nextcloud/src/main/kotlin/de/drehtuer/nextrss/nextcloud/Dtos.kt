package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import de.drehtuer.nextrss.domain.entry.Item
import de.drehtuer.nextrss.domain.login.LoginFlowStart
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How Nextcloud's JSON is read: fields the app does not use are ignored, a null where a default exists takes it. */
val NextcloudJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

// News API v1-3: https://nextcloud.github.io/news/api/api-v1-3/
//
// The list of each answer is required. News answers some requests it refuses with 200 and only {"message": "…"};
// read as an empty list, that answer would make the sync delete every local folder, feed or item.

@Serializable
data class FoldersResponse(val folders: List<FolderDto>)

@Serializable
data class FolderDto(val id: Long, val name: String)

@Serializable
data class FeedsResponse(val feeds: List<FeedDto>)

@Serializable
data class FeedDto(
    val id: Long,
    val url: String,
    val title: String,
    val faviconLink: String? = null,
    val folderId: Long? = null,
)

@Serializable
data class ItemsResponse(val items: List<ItemDto>)

@Serializable
data class ItemDto(
    val id: Long,
    val feedId: Long,
    val title: String? = null,
    val author: String? = null,
    val url: String? = null,
    val pubDate: Long = 0,
    val body: String? = null,
    val enclosureMime: String? = null,
    val enclosureLink: String? = null,
    val unread: Boolean = true,
    val starred: Boolean = false,
)

@Serializable
data class ItemIdsRequest(val itemIds: List<Long>)

// Login Flow v2: https://docs.nextcloud.com/server/latest/developer_manual/client_apis/LoginFlow/

@Serializable
data class LoginFlowResponse(val poll: Poll, val login: String) {
    @Serializable
    data class Poll(val token: String, val endpoint: String)
}

@Serializable
data class LoginGrantedResponse(val server: String, val loginName: String, val appPassword: String) {
    override fun toString(): String = "LoginGrantedResponse(server=$server, loginName=$loginName, appPassword=***)"
}

fun FoldersResponse.toFolders(): List<Folder> = folders.map { Folder(it.id, it.name) }

/** Folder 0 is how older News versions report "no folder". */
fun FeedsResponse.toFeeds(): List<Feed> =
    feeds.map { Feed(it.id, it.title, it.url, it.faviconLink, it.folderId?.takeIf { id -> id != 0L }) }

/** Every item of the answer, with the server's read and starred state. */
fun ItemsResponse.toItems(): List<Item> = items.map {
    Item(
        id = it.id,
        feedId = it.feedId,
        title = it.title,
        author = it.author,
        url = it.url,
        pubDate = it.pubDate,
        body = it.body,
        enclosureMime = it.enclosureMime,
        enclosureLink = it.enclosureLink,
        unread = it.unread,
        starred = it.starred,
    )
}

fun LoginFlowResponse.toStart(): LoginFlowStart =
    LoginFlowStart(loginUrl = login, pollEndpoint = poll.endpoint, pollToken = poll.token)
