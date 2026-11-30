# Database

The local copy of feeds and unread entries, and the queue of read-marks for the server, are kept in a Room database
in `:data`. The database only persists what `:domain` decided; it makes no decisions of its own (see
[Architecture](architecture.md#modules)).

| Property | Value |
| --- | --- |
| Class | `NextRssDatabase` (`data/src/main/kotlin/de/drehtuer/nextrss/data/NextRssDatabase.kt`) |
| File | `nextrss.db` in the app's database directory; excluded from backup |
| Schema version | 1 |
| Exported schema | [`data/schemas/de.drehtuer.nextrss.data.NextRssDatabase/1.json`](../data/schemas/de.drehtuer.nextrss.data.NextRssDatabase/1.json) |
| Access | `RoomLocalStore`, which implements `EntryStore`, `PendingOpStore` and `LocalData` of `:domain` |

There is one account at a time, so no table has an account column; logout deletes everything. Server ids are the
primary keys.

## Tables

```mermaid
erDiagram
    feeds ||--o{ items : "feedId, ON DELETE CASCADE"
    feeds {
        INTEGER id PK
        TEXT title
        TEXT url
        TEXT faviconLink
        INTEGER folderId
    }
    items {
        INTEGER id PK
        INTEGER feedId FK
        TEXT title
        TEXT author
        TEXT url
        INTEGER pubDate
        TEXT body
        TEXT enclosureMime
        TEXT enclosureLink
        INTEGER starred
        INTEGER unread
    }
    pending_ops {
        INTEGER itemId PK
        TEXT op
        INTEGER createdAt
    }
```

### `feeds`

The feeds subscribed in Nextcloud News. Feeds are managed in Nextcloud, never in the app.

| Column | Type | Null | Meaning |
| --- | --- | --- | --- |
| `id` | INTEGER | no | server id, primary key |
| `title` | TEXT | no | shown as the entry's source |
| `url` | TEXT | no | the feed's address |
| `faviconLink` | TEXT | yes | stored, not shown yet |
| `folderId` | INTEGER | yes | Nextcloud folder; `null` for no folder. Stored, not used yet. |

### `items`

The unread entries.

| Column | Type | Null | Meaning |
| --- | --- | --- | --- |
| `id` | INTEGER | no | server id, primary key |
| `feedId` | INTEGER | no | `feeds.id`; deleting the feed deletes its items |
| `title` | TEXT | yes | plain text (markup removed, entities decoded); `null` shows the "(untitled)" placeholder |
| `author` | TEXT | yes | |
| `url` | TEXT | yes | the entry's web page; base for relative URLs in the body |
| `pubDate` | INTEGER | no | publish date in seconds since the epoch |
| `body` | TEXT | yes | HTML as the server sent it; parsed into content blocks when the entry is opened, never stored parsed |
| `enclosureMime`, `enclosureLink` | TEXT | yes | the attachment |
| `starred` | INTEGER (boolean) | no | stored for the star feature, not used yet |
| `unread` | INTEGER (boolean) | no, default `1` | always `1` for now: an entry marked read is deleted instead (see below) |

Indices: `index_items_feedId` (`feedId`, for the foreign key) and `index_items_pubDate_id` (`pubDate`, `id`, for the
list order).

### `pending_ops`

Changes made on the device that the server has not confirmed yet. There is no foreign key to `items`, because an item
is deleted from `items` the moment it is marked read, while its op waits for delivery.

| Column | Type | Null | Meaning |
| --- | --- | --- | --- |
| `itemId` | INTEGER | no | the item's server id, primary key: one op per item |
| `op` | TEXT | no | `READ` (the only op so far) |
| `createdAt` | INTEGER | no | seconds since the epoch |

One row per item means that a later op replaces an earlier one. A future `UNREAD` op will plug in there.

## Queries

All queries are in `EntryDao`.

| Query | SQL (shortened) | Used for |
| --- | --- | --- |
| `unreadEntries()` | `SELECT items.id, items.title, feeds.title, items.pubDate FROM items JOIN feeds … WHERE items.unread = 1 ORDER BY items.pubDate DESC, items.id DESC` | the entry list and the widget, as a `Flow` that emits on every change |
| `entry(itemId)` | `SELECT items.*, feeds.title FROM items JOIN feeds … WHERE items.id = :itemId` | opening an entry |
| `feedIds()`, `itemIds()` | `SELECT id FROM feeds` / `items` | reconciliation |
| `pendingOps()` | `SELECT * FROM pending_ops ORDER BY createdAt, itemId` | delivering read-marks, oldest first |
| `pendingItemIds()` | `SELECT itemId FROM pending_ops` | reconciliation |

The list order, newest first with the id as tie-breaker, is the same as `ENTRY_ORDER` in `:domain`, so entries with
the same publish date keep their order across refreshes.

## Transactions

Every change goes through `RoomLocalStore`, and each method is one transaction.

| Method | Steps | Called by |
| --- | --- | --- |
| `apply(plan)` | 1. delete `plan.feedIdsToDelete` (their items go with them); 2. delete `plan.itemIdsToDelete`; 3. upsert `plan.feedsToUpsert`; 4. upsert `plan.itemsToUpsert` | each successful sync |
| `markRead(itemId, at)` | delete the item if it is unread; if one was deleted, upsert `pending_ops(itemId, READ, at)`. Returns whether an item was deleted. | opening an entry |
| `remove(ops)` | delete each op matching all of `itemId`, `op` and `createdAt` | after the server confirmed the ops |
| `clear()` | delete all feeds (their items go with them), delete all ops | logout |

Details:

- **Upsert, not replace.** `INSERT OR REPLACE` on `feeds` would delete the old row and, through the foreign key, all
  of its items. Room's `@Upsert` updates in place.
- **Feeds before items.** In `apply`, feeds are written before items, so an item's feed always exists.
- **Chunked deletes.** Id lists are deleted in chunks of 500, below SQLite's limit on the number of parameters.
- **Exact op removal.** `remove` matches the full op, so an op queued again for the same item after the delivery
  started survives and is sent next time.

## Life of an entry

```mermaid
stateDiagram-v2
    [*] --> Stored: sync, unread on the server
    Stored --> Stored: sync, still unread (updated)
    Stored --> [*]: sync, read elsewhere or purged
    Stored --> Queued: opened on the device
    Queued --> [*]: read-mark delivered
```

- **Stored:** a row in `items`.
- **Queued:** no row in `items`, a `READ` row in `pending_ops`. A sync in this state skips the item even if the server
  still reports it as unread, so it cannot reappear before its read-mark is delivered. Read-marks are delivered at the
  start of every sync and shortly after an entry is opened.

## Changing the schema

- Raise the version in `@Database`, keep the exported JSON of every version in `data/schemas/`, and add a migration.
  There is none yet.
- Update this document and the test fixtures with the schema.
- `design.md` §6 lists a column `fetchedAt` that was not implemented; this document follows the code.

## Tests

- `NextRssDatabaseTest`: the DAO on an in-memory database under Robolectric.
- `RoomLocalStoreContractTest` runs `EntryStoreContract` from `:domain`'s test fixtures, the same cases the in-memory
  fake has to pass, against the Room implementation.
- `DeepLinkTest` (instrumented) uses the real database on the emulator.
