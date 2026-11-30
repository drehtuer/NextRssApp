# Nextcloud adapter

The module `:nextcloud` is the app's only connection to the Nextcloud instance. It is a plain Kotlin/JVM module that
implements two interfaces of `:domain`:

| Interface (`:domain`) | Implementation | Protocol |
| --- | --- | --- |
| `LoginFlowService` | `NextcloudLoginFlowService` | [Login Flow v2](https://docs.nextcloud.com/server/latest/developer_manual/client_apis/LoginFlow/) and app password revocation |
| `NewsService` | `NextcloudNewsService` | [News API v1-3](https://nextcloud.github.io/news/api/api-v1-3/) |

Both are created by the `Nextcloud` object (`Nextcloud.loginFlowService(client)`, `Nextcloud.newsService(client,
credentials)`) on an OkHttp client from `NextcloudHttp.client()`. The module makes no decisions about what to sync or
when; it sends requests and maps their outcome to `:domain` types. How the results are used is described in
[Architecture](architecture.md).

Sources: `nextcloud/src/main/kotlin/de/drehtuer/nextrss/nextcloud/Nextcloud.kt` (client, services, error mapping) and
`Dtos.kt` (JSON).

## HTTP client

`NextcloudHttp.client()` builds the one OkHttp client the app uses, for Nextcloud and for content images.

| Setting | Value | Why |
| --- | --- | --- |
| HTTP cache | none | Nothing from the server is stored on disk. |
| Plain HTTP | refused by a network interceptor | Every request, including every redirect, must be HTTPS. A plain-HTTP request fails with an `IOException` before anything is sent. |
| HTTPS → HTTP redirects | not followed (`followSslRedirects(false)`) | A downgrade is returned as it is, not followed. |
| Certificates | system trust store | The instance has a publicly trusted certificate; no pinning, no custom trust. |
| Timeouts | 15 s connect, 30 s read | Bounds how long a login step or a sync can take. |
| `User-Agent` | `NextRss (Android)` | Nextcloud shows it in the list of devices and sessions. |
| Authentication | HTTP Basic, `loginName:appPassword` | Added per request, see below. |

Credentials travel as a Retrofit `@Tag` on each request; an application interceptor turns the tag into the
`Authorization` header. A request without the tag (Login Flow requests, images) goes without credentials. The app
password and the `Authorization` header are never logged; `Credentials.toString()` and `LoginFlowStart.toString()`
mask the secrets.

Every call passes an absolute URL built from the server URL of the account. Retrofit's base URL
(`https://nextcloud.invalid/`) is never used.

## Error mapping

All requests except the login initiation go through one function, `request()`, which maps every failure to a
`ServiceError` of `:domain`:

| Failure | `ServiceError` |
| --- | --- |
| HTTP `401` | `Authentication` |
| any other non-2xx status | `Server(status)` |
| JSON that cannot be read | `Server(null)` |
| `IOException`: no network, DNS failure, timeout, refused connection, TLS failure (untrusted certificate), plain HTTP refused | `Connectivity` |

A TLS failure is a connectivity error and is never retried over HTTP. In the app, `Connectivity` is shown as "The
server could not be reached", `Authentication` leads to the reconnect prompt, and `Server` is shown as a server error
(see [sync status](architecture.md#sync-status)).

## Login

The app never sees the user's Nextcloud password. The user logs in in the phone's browser, and Nextcloud gives the app
an app password of its own. The steps are driven by the [login state machine](architecture.md#login); this section
describes the requests.

```mermaid
sequenceDiagram
    participant App
    participant Browser
    participant Nextcloud
    App->>Nextcloud: POST {server}/index.php/login/v2
    Nextcloud-->>App: 200 login URL, poll endpoint and token
    App->>Browser: open login URL (ACTION_VIEW)
    Browser->>Nextcloud: user logs in and grants access
    Note over App: no request while the browser is in front
    App->>Nextcloud: POST {poll endpoint} token=... (when the app is back in front)
    alt access granted
        Nextcloud-->>App: 200 server, loginName, appPassword
    else not granted yet, or flow expired
        Nextcloud-->>App: 404
    end
```

### Initiate

`POST {server}/index.php/login/v2`, no body, no credentials. `{server}` is the normalized HTTPS URL the user entered
(`ServerUrl.parse` in `:domain`: a missing scheme becomes `https://`, any other scheme is rejected before a request is
sent).

Response (`LoginFlowResponse`):

```json
{ "poll": { "token": "…", "endpoint": "https://cloud.example.org/login/v2/poll" }, "login": "https://cloud.example.org/login/v2/flow/…" }
```

| Outcome | `InitiateResult` |
| --- | --- |
| 2xx with readable JSON | `Started(LoginFlowStart(loginUrl, pollEndpoint, pollToken))` |
| non-2xx status, or JSON that is not a Login Flow answer | `Failed(NotNextcloud)`: "This server does not answer like a Nextcloud server" |
| `IOException` | `Failed(Unreachable(Connectivity))` |

### Poll

`POST {poll endpoint}`, form body `token={poll token}`, no credentials. It is sent only when the app returns to the
foreground or the user taps "Check again".

| Response | `PollResult` |
| --- | --- |
| `200` with `{"server": …, "loginName": …, "appPassword": …}` | `Granted(Credentials(server, loginName, appPassword))` |
| `404` | `NotYet`: not granted yet. Nextcloud answers the same for an expired flow; the state machine tells them apart by the flow's age (20 minutes). |
| `200` without body, or a `server` that is not an HTTPS URL | `Failed(Server(null))` |
| any other status or failure | `Failed(error)` from the [error mapping](#error-mapping) |

The `server` the poll returns is normalized with `ServerUrl.parse` and used for every later request; it can differ from
what the user typed. A `server` that is not HTTPS is refused, so a misconfigured instance cannot downgrade the account.

### Revoke the app password (logout)

`DELETE {server}/ocs/v2.php/core/apppassword` with header `OCS-APIRequest: true` and the credentials to revoke. 2xx is
success; failures go through the [error mapping](#error-mapping). The logout use case treats `Authentication` as
success, because a password the server rejects is already invalid. Any other failure makes the user confirm a
local-only logout.

## Sync

A sync is run by `SyncEngine` in `:domain` and uses three News API requests, all at
`{server}/index.php/apps/news/api/v1-3` with the account's credentials. If no account is loaded, every call fails with
`Authentication` without sending a request.

```mermaid
sequenceDiagram
    participant Engine as SyncEngine
    participant News as News API
    Engine->>News: PUT /items/read/multiple (queued read-marks)
    News-->>Engine: 2xx
    Engine->>News: GET /feeds
    News-->>Engine: feeds
    Engine->>News: GET /items?type=3&id=0&getRead=false&batchSize=-1
    News-->>Engine: unread items
    Note over Engine: reconcile, then one database transaction
```

Read-marks are delivered first so that the item list fetched afterwards already reflects them. If delivering them
fails, the sync stops before fetching anything, so entries read on the device cannot come back as unread. Any failure
stops the sync and leaves the local entries as they are.

### Deliver read-marks

`PUT /items/read/multiple`, body `{"itemIds": [1, 2, 3]}`. Sent only if read-marks are queued; with an empty queue
`ReadMarkPusher` succeeds without a request. On 2xx exactly the ops that were sent are removed from the queue. An op
queued for the same item in the meantime stays. Marking an item read twice is harmless on the server, so a mark that
was confirmed but not yet removed (process killed) is simply sent again.

The same delivery runs on its own after an entry is opened (work `"push-reads"`, see
[Android adapter](android.md#background-work)).

### Feeds

`GET /feeds`. Fields used (`FeedDto`); all others are ignored:

| JSON | Domain `Feed` | Notes |
| --- | --- | --- |
| `id` | `id` | required |
| `title` | `title` | required |
| `url` | `url` | required |
| `faviconLink` | `faviconLink` | optional |
| `folderId` | `folderId` | optional; `0` (older News versions) becomes `null` |

### Unread items

`GET /items?type=3&id=0&getRead=false&batchSize=-1`: all feeds (`type=3`, `id=0`), unread only, all at once. Fields
used (`ItemDto`):

| JSON | Domain `Item` | Notes |
| --- | --- | --- |
| `id`, `feedId` | `id`, `feedId` | required |
| `title`, `author`, `url`, `body` | same | optional; the title is turned into plain text during reconciliation |
| `pubDate` | `pubDate` | seconds since the epoch, `0` if missing |
| `enclosureMime`, `enclosureLink` | same | optional |
| `unread` | — | an item with `unread: false` is left out |
| `starred` | `starred` | stored, not used yet |

### Reconciliation

`reconcile()` in `:domain` turns the answers into a `SyncPlan` without touching the database:

- every feed the server returned is upserted; local feeds it did not return are deleted, together with their items;
- every unread item of a returned feed is upserted, except items read on the device whose read-mark is still queued;
- local items the server did not return (read elsewhere, or purged) are deleted, again except items with a queued
  read-mark.

`RoomLocalStore.apply(plan)` applies the plan in one transaction (see [Database](database.md#transactions)).

## Known limitations

- **An answer without its list is read as an empty list.** `feeds` and `items` default to an empty list. A `2xx`
  answer that is valid JSON but lacks the key (for example `{"message": "…"}`) therefore counts as "no feeds", and
  the sync deletes all local entries. It should fail as `Server(null)` instead (to be fixed with tasks.md 5.1).
- The test fixtures in `nextcloud/src/test/resources/api/` are written from the API documentation, not captured from
  the user's instance (tasks.md 5.1).
- Every sync downloads all unread items. Incremental sync (`/items/updated`) is planned with scheduled sync.
