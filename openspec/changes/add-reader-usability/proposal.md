# Proposal

## Why

The MVP shows one list of everything unread and forgets an entry once it has been read. That works for skimming, but it is not enough for daily reading. You cannot keep an entry for later, undo an accidental read, look at one feed or folder on its own, or move from one entry to the next without going back to the list. This is phase 2 of the roadmap in `add-mvp-reader`. It turns the reader into one you can use every day, before the image-heavy phases (offline images, per-feed display modes, comics) build on it.

## What Changes

- **Star and unstar** an entry from the entry view. **Mark an entry unread** from the entry view. Both take effect on the device at once. They wait in the persistent queue, like read-marks, until Nextcloud confirms them.
- **Swipe between entries** in the entry view, through the list the entry was opened from and in that list's order. Each entry you swipe to is marked read, as if you had opened it.
- **State filters** in the entry list: Unread (the default), Read and Starred.
- **Folder and feed lists:** a drawer lists "All feeds", the Nextcloud folders with their feeds, and the feeds without a folder, each with its unread count. Choosing one limits the list to that folder or feed. The app remembers the chosen filter and list across restarts.
- **Read entries are kept on the device:** each sync also fetches the newest 200 items of all feeds, read or not, and every starred item. The Read and Starred filters therefore work offline. **BREAKING (internal):** reading an entry no longer deletes it from the local database; it keeps the entry with a read flag. This needs a Room migration (schema 1 → 2).
- **Folders are synced:** each sync downloads the folder list.
- **Configurable widgets:** when you place a widget, you choose what it shows: all unread entries, starred entries, or the unread entries of one folder or feed. You can reconfigure it later. Several widgets can show different lists. The header shows the list's name.
- **Entry view actions:** open the entry's page in the browser, and share its title and link through the Android share sheet.
- **Immersive reading mode:** a toggle in the entry view hides the app bar and the system bars, so only the text and images remain. A tap on the content brings the controls back. The app remembers the mode.
- Read and starred rows look different in the lists. A starred entry has a star marker; a read entry is dimmed.

### Out of scope

- "Mark all read", sorting other than newest first, and a search. They were not asked for in this phase.
- Image caching, scheduled sync and incremental sync (`/items/updated`): phase 3.
- Per-feed display modes and the alt-text option: phase 4. Font size and colors of the reader and the widget: phase 6.
- Adding, removing or organizing feeds and folders. This stays in Nextcloud.

## Capabilities

### New Capabilities

- `entry-filters`: which entries a list contains. The state filters Unread, Read and Starred; the sources (all feeds, a folder, a feed); the unread counts per source; and the ordering. The in-app list and the widgets both use it.

### Modified Capabilities

These capabilities are defined by the in-flight change `add-mvp-reader`. They reach `openspec/specs/` when that change is archived, which has to happen before this change is archived.

- `entry-list`: the list shows the chosen filter and source instead of only unread entries. Adds the drawer, the filter control, row styles for read and starred entries, and empty states for each filter.
- `entry-view`: adds star/unstar, mark unread, swiping between entries, open in browser, share and the immersive reading mode. "Mark read on open" now also applies to entries reached by swiping. An entry you marked unread is not marked read again while you are still looking at it.
- `feed-sync`: the read-mark queue becomes a queue of state changes (read, unread, star, unstar). Sync also downloads folders, the newest 200 items and all starred items, and keeps read entries inside that window.
- `home-widget`: each widget has its own list, chosen when it is placed and changeable later. The header shows the list's name. A widget whose folder or feed no longer exists falls back to all feeds and keeps its state filter.

## Impact

- `:domain`: an entry filter model and its matching rules; star/unread use cases; a state-change queue with ops READ, UNREAD, STAR and UNSTAR; reconciliation over unread, recent and starred items, which keeps the values of pending ops; an entry-view pager model; a per-widget configuration model.
- `:nextcloud`: `GET /folders`; `GET /items` with `getRead=true` (newest 200) and `type=2` (starred); `POST /items/{unread,star,unstar}/multiple`, and `POST` for `read/multiple` too: v1-3 routes these four only for `POST`, while the MVP sends `PUT`.
- `:data`: Room schema version 2, with a `folders` table and `pending_ops` keyed by item and kind (read or starred), plus a migration from version 1; queries per filter and source, and unread counts; DataStore keys for the chosen filter, the immersive mode and the per-widget configuration.
- `:app`: a navigation drawer and filter control in the entry list; a horizontal pager and new actions in the entry view; immersive mode through `WindowInsetsControllerCompat`; a widget configuration activity (`android:configure`, reconfigurable); share and browser intents.
- Visual design: the phase 2 rows of the screen inventory go to Claude Design as a handoff, like phase 1. Until it arrives, the UI is built from the existing theme components.
- Docs: `doc/architecture.adoc` (screens, transitions, entry-view and widget states), `doc/android.adoc` (wiring, the push worker, routes and deep links, the entry pager, the per-instance widget and its configuration activity), `doc/database.adoc` (schema 2, migration), `doc/nextcloud.adoc` (new requests).
- No new third-party libraries are planned. The pager comes from Compose Foundation, the drawer from Material 3.
