# Design

## Context

This change builds on the MVP as it is implemented (see `add-mvp-reader/design.md` and `doc/architecture.adoc`, `doc/android.adoc`, `doc/database.adoc`, `doc/nextcloud.adoc`). The parts phase 2 touches:

- **`:domain`.** `EntryStore` exposes only `unreadEntries()`. `markRead` deletes the item row and queues a `READ` op. `PendingOp.Op` has only `READ`. `reconcile()` builds a `SyncPlan` from feeds and unread items, and skips every item that has a pending op.
- **`:data`.** Room is at schema 1, with the tables `feeds`, `items` (already with `unread` and `starred` columns, and `unread` always 1) and `pending_ops`. `pending_ops` has `itemId` as its primary key, so one op per item. The only DataStore holds the encrypted credentials.
- **`:nextcloud`.** It calls `GET /feeds`, `GET /items?type=3&getRead=false&batchSize=-1` and `PUT /items/read/multiple`. The News app routes `read/multiple` with `PUT` only under v1-2; under v1-3 it is `POST`, so the MVP's call does not match a route (see Risks). `toUnreadItems()` drops read items. It does not call `GET /folders`.
- **`:app`.** The routes are `EntriesRoute` and `EntryRoute(itemId)`. `NextRssWidget` renders one shared `WidgetState` flow for all widget instances. `PushReadsWorker` runs as the unique work `"push-reads"`.

The project rules still apply. Every decision goes in `:domain`, and Android-facing classes stay thin. Work is test-first. Every state machine is tested exhaustively. The docs change in the same commit as the behaviour.

## Goals / Non-Goals

**Goals:**

- One definition of "which entries a list contains" (`EntryList`). The in-app list, the entry pager and every widget use it, and the Room query and the in-memory fake are both tested against it.
- Read and starred changes go through one queue. The queue is correct when a change is made while an earlier one is still in flight.
- The schema migration keeps every queued read-mark.

**Non-Goals:**

- Incremental sync and `lastModified` (phase 3). This phase still replaces the local set on each sync. The set is now larger, but still bounded.
- Paging read history from the server: the Read list is the sync window and nothing more.
- Per-widget appearance (phase 6).

## Decisions

### 1. The list model: `EntryList` = state filter × source

```text
  EntryList(state: Unread | Read | Starred, source: All | Folder(id) | Feed(id))
       |
       +-- matches(item, feed): Boolean            -- the rule, in :domain
       +-- resolve(folders, feeds): EntryList      -- unknown folder/feed -> All, same state
       +-- title(folders, feeds): ListTitle        -- "All feeds" / folder name / feed title
```

- `EntryList` is a serializable value type in `:domain`. The entry list, `EntryRoute`, the widget configuration and the settings store all carry it, so the app list and a widget showing "the same list" are equal by definition.
- `EntryStore.entries(list): Flow<List<EntrySummary>>` replaces `unreadEntries()`. `EntrySummary` gains `unread` and `starred` for the row styles.
- In `:data`, Room runs one parameterized query with the same semantics. `WHERE` combines a state predicate with optional `feedId` and `folderId` predicates, and the order is still `pubDate DESC, id DESC`. To keep the SQL and `matches()` from drifting apart, the scenarios of `entry-filters` are written once as a contract test in `:domain`'s `testFixtures`. That test runs against both the in-memory fake (JVM) and `RoomLocalStore` (Robolectric).
- Unread counts: `:data` returns raw counts per feed (`SELECT feedId, COUNT(*) … WHERE unread = 1 GROUP BY feedId`). The `sourceTree(folders, feeds, counts)` function in `:domain` builds the drawer: All, then each folder with its feeds, then the feeds without a folder, with folder and total sums. The folder grouping is a decision, so it lives in `:domain`, not in SQL.

*Alternative:* one query and DAO method per (state, source kind). That is six queries with the same shape. Rejected because the parameterized query plus a contract test keeps a single source of truth.

### 2. Read entries stay on the device

- `markRead` now sets `items.unread = 0` instead of deleting the row. The MVP's deletion only existed to keep the unread-only list trivially correct, and the list now filters by flag.
- The sync window is every unread item, the 200 newest items read or not, and every starred item. "Newest" is the server's order for `type=3&getRead=true&batchSize=200`, which is descending item id, so arrival order. The window size is a constant in `:domain` (`RECENT_ITEM_COUNT = 200`).
- This is three item requests per sync:

```text
  GET /items?type=3&id=0&getRead=false&batchSize=-1     unread (as in the MVP)
  GET /items?type=3&id=0&getRead=true&batchSize=200     newest 200, read or not
  GET /items?type=2&id=0&getRead=true&batchSize=-1      all starred
```

  The answers overlap. `reconcile()` merges them by item id, and the copies are identical because the server returns them from one state.
- The `:nextcloud` mapping keeps the `unread` flag (`toItems()` replaces `toUnreadItems()`), and `Item` gains `unread: Boolean`.

*Alternatives:* an `/items/updated?lastModified=` window (needs the unverified timestamp unit, which is phase 3), and fetching read entries on demand (online only, a second loading path). The user chose the newest-200 window.

### 3. One queue for read and starred state

```text
  pending_ops
  ---------------------------------------
  itemId     PK part 1
  kind       PK part 2   READ | STARRED
  value      INTEGER     1 = read / starred, 0 = unread / unstarred
  createdAt  INTEGER     epoch seconds; identifies the exact op that was sent
```

- **Latest value per (item, kind) wins.** Reading, then starring, are two rows and both are delivered. Reading, then marking unread, is one row holding the later value.
- **No cancellation.** The MVP design planned "READ then UNREAD = nothing". That cancellation is wrong when the READ is already in flight: the server applies the READ, the pusher then deletes the cancelled row, and the user's UNREAD is lost. Instead the newer op replaces the older row with a new `createdAt`. The pusher removes only the exact ops it sent (`itemId`, `kind`, `value`, `createdAt`), as it does today, so the newer op stays queued and goes out next. Redundant deliveries are idempotent on the server.
- **Delivery.** `StateChangePusher` replaces `ReadMarkPusher`. It groups the ops into up to four requests, which run in a fixed order: `read`, `unread`, `star`, `unstar` (`POST /items/{read,unread,star,unstar}/multiple` with `{"itemIds":[…]}`, News API v1-3). After each successful request it removes the ops of that request. The first failure stops delivery and fails the sync, as the MVP does. Ops already confirmed are not sent again.
- **Reconciliation.** `reconcile()` no longer skips items that have pending ops. It upserts them with the pending value overriding the server's value for that kind, so a starred-but-undelivered entry stays starred and the server's other fields (title, body) are still updated. Items with a pending op are never deleted, even outside the window. They leave on the first sync after delivery.
- **Use cases.** `MarkRead`, `MarkUnread` and `SetStarred` in `:domain` call `EntryStore.setRead(itemId, read, at)` and `EntryStore.setStarred(itemId, starred, at)`. Each of these is one Room transaction that updates the flag and upserts the op. `onChanged` then starts the prompt delivery and updates the widgets.
- **One at a time.** `SyncEngine` guards syncs and deliveries with one lock. A change delivered while a sync downloads would leave the queue before the sync stores its older download, which would then undo the change on the device until the next sync (found on a Pixel 5, 2026-12-26). With the lock it stays queued, and so protected, until the download is stored.
- **Worker.** `PushReadsWorker` becomes `PushChangesWorker`, unique work `"push-changes"`, with the same policy and constraints as before. `NextRssWorkerFactory` also maps the old class name, so a `"push-reads"` request that is still queued in WorkManager's database during the update still runs.

### 4. Folders

- There is a new table `folders(id PK, name)`. `GET /folders` is the first download after the push. The folder plan joins the `SyncPlan` (`foldersToUpsert`, `folderIdsToDelete`).
- `feeds.folderId` gets no foreign key. Nextcloud removes the feeds of a deleted folder itself, and the next sync removes them locally. A feed whose `folderId` names an unknown folder is listed with the feeds that have no folder (`sourceTree` decides this).

### 5. Settings store: remembered list, immersive mode, widget lists

- `:domain` defines `ReaderSettings` (`appList: EntryList`, `immersive: Boolean`, `widgetLists: Map<Int, EntryList>`) and `SettingsStore` (a `Flow<ReaderSettings>` and update functions).
- `:data` implements it as a core DataStore with kotlinx.serialization JSON in `noBackupFilesDir/settings.json`. Both libraries are already dependencies, so nothing new is added. The file holds no secrets, so it is not encrypted.
- **After each sync**, `SyncEngine` calls `resolveLists(settings, folders, feeds)` in `:domain`. It rewrites every list whose folder or feed has disappeared to `All` with the same state, then the new settings are stored (entry-filters "Source that disappeared", home-widget "Widget whose source disappeared"). Resolving once, at sync time, means a feed that later reappears under the same id does not bring back a stale selection.
- **Logout** resets `appList` to the default and every widget's source to `All`, keeping each state filter. The next account may have different ids. Immersive mode is a reading preference and stays as it is.

### 6. Entry list UI

- The top bar shows the list title from `EntryList.title`. Its navigation icon opens a Material 3 `ModalNavigationDrawer` built from `sourceTree`.
- A `SingleChoiceSegmentedButtonRow` (Unread / Read / Starred) sits below the top bar. The selected item and the selected segment are both marked by more than color: an icon and the selected state's checkmark.
- Rows: a star icon for starred entries. Read rows use the `onSurfaceVariant` text color and a lighter title weight. Color is not the only signal: the title weight changes too, and the star is an icon.
- `EntryListViewModel` combines `settings.appList`, `store.entries(list)` and the sync status into `EntryListState`, which the `entryListState()` function in `:domain` computes. The empty-state kind (nothing unread, read or starred) comes from the list's state.

### 7. Entry view: pager with a frozen snapshot

```text
  EntryRoute(itemId, list: EntryList)
        |
        v  EntryPagerViewModel (thin) -> EntryPagerSession (:domain)
  snapshot = store.entryIds(list) taken once; if itemId is missing -> [itemId]
  start page = index of itemId
        |
  HorizontalPager(beyondViewportPageCount = 0)
        |  settledPage changes
        v
  session.onSettled(page): mark read unless the item is in session.keptUnread
  session.onMarkUnread(itemId): MarkUnread + add the item to keptUnread
```

- **The snapshot is the list's ids at the moment of opening**, kept in the `SavedStateHandle` (a `LongArray`) so it survives process death. Reads made while swiping change the lists underneath but not the pager (entry-view "Swipe between entries").
- **Marking happens on the settled page only.** The pager's prefetched neighbours are never marked read.
- `keptUnread` is per session. It implements "not marked read again until the user leaves the entry view". It lives in the `SavedStateHandle` too.
- **Pages render lazily.** Each page loads its `Entry` and parses its blocks when it is first composed. `OpenEntry` is split into `LoadEntry` (load and parse) and the mark-read decision in the session.
- **Widget taps** pass the widget's `EntryList` in the intent, so the pager swipes through the widget's list. The entry list underneath on the back stack is the app's own remembered list, as in the MVP.
- **Actions in the top bar:** star/unstar, mark unread, share and open in browser. Share and open in browser are left out when `item.url` is null. Star, mark unread and open in browser are buttons in the bar, mark unread right after the star; share and the immersive mode go into an overflow menu. Share uses `Intent.ACTION_SEND` (`text/plain`, title and link) with `Intent.createChooser`. Open in browser uses `ACTION_VIEW`, as content links already do.

### 8. Immersive reading mode: a small state machine

```text
  states: Off, Hidden (immersive, bars hidden), Shown (immersive, bars shown)
  events: Toggle, TapContent, Scroll, Leave

            Toggle            TapContent       Scroll        Leave
  Off       -> Hidden         (ignored)        (ignored)     (ignored)
  Hidden    -> Off            -> Shown         (ignored)     -> Off*
  Shown     -> Off            -> Hidden        -> Hidden     -> Off*

  * Leave restores the system bars; the persisted preference stays "on",
    so the next entry view starts in Hidden.
```

- The machine is in `:domain` (`ImmersiveMode`) and is tested for all 12 (state, event) pairs. The preference is `settings.immersive`. The start state is `Hidden` if the preference is on, otherwise `Off`.
- `:app` maps the states onto `WindowInsetsControllerCompat`: it hides or shows `systemBars()` with `BEHAVIOR_DEFAULT`, and animates the top bar's visibility. A tap is detected on the page background, after links and images have consumed their own taps. The content keeps its side padding (entry-view "Scrollable content"). `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` was used first, but with it the first edge swipe only showed the bars and turned the page, so going back took two swipes (found on the Pixel 10a in task 11.4).

### 9. Configurable widgets

- `widget_info.xml` gains `android:configure` pointing at `WidgetConfigActivity` and `android:widgetFeatures="reconfigurable"`. `configuration_optional` is deliberately left out, because the spec asks for the choice on placement.
- `WidgetConfigActivity` is a Compose activity that shows the state choice (Unread / Starred) and the same `sourceTree` as the drawer, without counts. It always finishes with `RESULT_OK`, because a `RESULT_CANCELED` would make the launcher drop a widget being placed. Cancelling stores nothing. A new widget has no entry in `widgetLists` yet, so it shows the default, all unread. A widget being reconfigured keeps the list it has.
- `NextRssWidget.provideGlance(context, id)` gets the instance's `appWidgetId` and combines `settings.widgetLists[appWidgetId]` (default: all unread), `store.entries(list)`, the folder and feed titles and the sync status. `widgetState()` in `:domain` then builds the state, which gains `title` and the empty kind. `NextRssWidgetReceiver.onDeleted` removes the instance's entry from the settings.
- **Header:** the list title opens `MainActivity` with the widget's list. `MainActivity` stores it as `appList`, so the app shows that list. The refresh button does the same as before.
- **Updates:** any change to entries, folders, feeds, settings or the sync status triggers `updateAll()`, as `WidgetUpdates` does today. Each instance recomputes its own list.

### 10. Navigation changes

```text
  EntriesRoute                     (list = settings.appList)
    +-- EntryRoute(itemId, list)   (pager over list's snapshot)
    +-- Settings / Licenses        (unchanged)
  deep links from widgets:
    row    -> EntryRoute(itemId, widgetList) on top of EntriesRoute
    header -> EntriesRoute after setting appList = widgetList
```

### 11. Room schema 2 and migration

Schema 2 adds `folders`, rebuilds `pending_ops` with the key `(itemId, kind)`, and adds the indexes `items(unread, pubDate, id)` and `items(starred)` for the list queries. The migration from 1 to 2 is written by hand, because Room's auto-migration cannot change a primary key:

```sql
CREATE TABLE folders (id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL);
CREATE TABLE pending_ops_new (itemId INTEGER NOT NULL, kind TEXT NOT NULL, value INTEGER NOT NULL,
                              createdAt INTEGER NOT NULL, PRIMARY KEY (itemId, kind));
INSERT INTO pending_ops_new SELECT itemId, 'READ', 1, createdAt FROM pending_ops;
DROP TABLE pending_ops;
ALTER TABLE pending_ops_new RENAME TO pending_ops;
CREATE INDEX ... ;
```

Items in schema 1 are all unread, so they need no change. The migration is tested with Room's `MigrationTestHelper` under Robolectric, against the exported `1.json`: a queued READ before the migration is a queued `(READ, 1)` after it.

### 12. Visual design

The phase 2 rows of the screen inventory (`add-mvp-reader/design.md` §13) go to Claude Design as a handoff, extended by what this change adds: the drawer with counts, the filter control, the immersive mode and the widget configuration screen. The screens are built first from the existing theme components (`ui/theme`). Applying the handoff is then a separate pass, as in phase 1.

## Risks / Trade-offs

- [The four multiple endpoints were checked against the News API v1-3 documentation (`docs/development/api/api-v1-3.md`) and the News app's `appinfo/routes.php`, not yet against the instance.] Under v1-3 all four are `POST` with `{"itemIds":[…]}`; `PUT` is routed only under v1-2, with the old body for star. The MVP's `PUT` on v1-3 therefore matches no route. → `:nextcloud` tests the method, path and body of all four against MockWebServer, and task 5.3 moves `read` to `POST` if the MVP fix has not done so already. Before the change is done, one star, one unstar and one mark unread are checked on the instance and in the Nextcloud web UI (tasks).
- [Three item requests per sync instead of one.] → The two new ones are bounded: 200 items, and the starred set, which is usually small. Incremental sync in phase 3 removes the repetition.
- [The Read list contains only the 200 newest items.] → This is by design (proposal), and the empty state and docs say "recently read". Phase 3's incremental sync can widen it.
- [The SQL query and `EntryList.matches()` drift apart.] → A shared contract test runs against both (§1).
- [A widget instance whose settings entry is missing, for example after a restore or a launcher quirk.] → It falls back to all unread, which is the default list.
- [Launchers differ in when they open the configuration activity.] → It is verified on the Pixel launcher only, the target device.
- [The pager swallows horizontal gestures near the screen edges, where the system back gesture lives.] → The pager's content keeps the existing side padding. Back gestures start at the very edge and are handled by the system before the pager sees them. This is verified on the device.
- [Immersive mode leaves the system bars hidden after leaving the entry view.] → `Leave` restores them, both in the state machine and in a `DisposableEffect`. A Robolectric test checks the controller calls.
- [A queued `"push-reads"` request from the MVP after the update.] → The worker factory maps the old class name (§3).

## Migration Plan

- Room 1 → 2 as in §11. There is no destructive fallback: a failed migration is a bug, and losing queued read-marks is not acceptable.
- Settings: the DataStore file does not exist on the first start after the update, and the defaults (all unread, immersive off, no widget lists) are exactly the MVP's behaviour.
- Widgets placed under the MVP have no entry in `widgetLists`, so they show all unread, as before. They can be reconfigured because `widget_info.xml` now declares `reconfigurable`.
- Rollback: the app is installed privately, not distributed. Going back to the MVP build requires clearing the app's data, because Room does not downgrade. That is acceptable, because a fresh login and sync restore everything except undelivered changes, so sync before rolling back.

## Open Questions

- The exact wording of the filter names and empty states ("Read" vs. "Recently read") is settled with the Claude Design handoff. It changes no behaviour.
