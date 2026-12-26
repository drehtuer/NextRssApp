# Tasks

Every task is test-first: write the tests from the spec scenarios, watch them fail, then implement until they pass. All Gradle commands run in the devcontainer with `devcontainer exec --workspace-folder . ./gradlew …`. When a task changes behaviour, a state machine, a screen transition, a request or the schema, it updates the matching document in `doc/` in the same commit. Check every AsciiDoc file with the `docs` image command from `.claude/CLAUDE.adoc` before pushing.

## 0. Carried over from add-mvp-reader

These tasks were still open when `add-mvp-reader` was archived (see its tasks.md, "Carried over"). Their numbers are those of that change.

- [x] 0.1 (MVP 2.4) Add fixtures of real item bodies exported from the user's Nextcloud News instance, including several webcomic feeds, and fixture tests asserting the expected blocks. Penny Arcade's comic items carry only `New Comic: <title>` and no image, which is the feed's content and not a parser fault. Verify that every fixture parses without exceptions.
- [ ] 0.2 (MVP 5.1) Replace the hand-written `api/feeds.json` and `api/items.json` with sample JSON captured from the user's instance. Verify that the deserialization tests pass with it.
- [ ] 0.3 (MVP 9.4) The widget picker on the Pixel 10a shows no preview. Find the cause from the launcher's log and fix it. Verify on the Pixel 10a that the picker shows the preview, that the small and large sizes work, that refresh updates the list, that a tapped entry opens with Back leading to the list, and that an entry read there disappears from a widget showing unread entries.
  - [x] Cause: the phone's home screen is Nova Launcher, which shows only `previewImage`; `widget_info.xml` declared only `previewLayout`. Fixed by adding `previewImage` (light and `night` PNGs drawn from `widget_preview.xml` by `WidgetPreviewImageTest`, which also checks them against the layout).
  - [x] Confirmed on the Pixel 10a with Nova Launcher: the picker shows the preview in dark mode, small (2x2), default (3x3) and tall sizes work, refresh updates the list, a tapped entry opens with Back leading to the list, and the read entry leaves the unread widget. The widget was blank for about half a second when a refresh started; fixed by drawing it only once its list is read, confirmed on the phone.
  - [ ] Still open: the preview in light mode. Nova kept its own dark theme when the phone was switched to light.
- [ ] 0.4 (MVP 11.1) Review line and branch coverage per module against the threshold the user sets in SonarCloud. Verify that no hand-written class in `:domain` or `:nextcloud` is below it, and that uncovered code in `:data` and `:app` is limited to thin adapters.
  - [x] Reviewed `:domain` and `:nextcloud`: every line is covered in both. Branch coverage is 93.5 % and 76.8 %, lowest in `LoginController` (52 %) and `Nextcloud.kt` (75 %). The missed branches are the ones the Kotlin compiler generates for suspend calls and for exhaustive `when`s, not untested cases.
  - [x] Reviewed `:data` and `:app` in SonarCloud's analysis of `main` (`1a40e52`): 37 uncovered lines. 15 are `KeystoreSecretCipher`, which the instrumented tests cover; the rest are wiring, such as the widget's `provideGlance`, and closing braces that Compose generates code for.
  - [ ] Still open: the user sets the threshold in SonarCloud, whose quality gate has no coverage condition yet. A threshold on line coverage fits; one on branch coverage would fail on generated code.
- [x] 0.5 (MVP 11.4) Offline round trip on the Pixel 10a: read entries in airplane mode, restart the app, go online, refresh. Verify that the reads arrive on the server and the entries do not reappear.
  - Done with only NextRss's network cut instead of airplane mode, which would have dropped the adb connection.
- [ ] 0.6 (MVP 11.5) Revoke the app password in Nextcloud's settings and refresh. Verify that the reconnect prompt appears and that logging in again works.

## 1. Prerequisite

- [x] 1.1 Archive `add-mvp-reader` once its open tasks are done or deliberately carried over (`openspec archive add-mvp-reader`). Verify that `openspec list --specs` lists `entry-list`, `entry-view`, `feed-sync`, `home-widget`, `nextcloud-auth` and `app-settings`, and that `openspec validate add-reader-usability --strict` reports no "target spec does not exist" notice.

## 2. Domain: lists and filters (`:domain`)

- [x] 2.1 Tests, then implement `EntryList` (state × source), `matches(item, feed)`, `resolve(folders, feeds)` and `title(folders, feeds)` (design §1). Verify that tests cover every entry-filters scenario, including a source that disappeared.
- [x] 2.2 Tests, then implement `sourceTree(folders, feeds, unreadCounts)`: All, then folders with their feeds, then feeds without a folder or with an unknown folder; folder sums and the total. Verify the tests for "Unread counts per source" and the drawer order.
- [x] 2.3 Add `Folder`, `Item.unread` and `EntrySummary.unread`/`starred`, and replace `EntryStore.unreadEntries()` with `entries(list)`, `entryIds(list)`, `folders()` and `unreadCounts()`. Extend the in-memory fake in `testFixtures` and add the shared entry-filters contract test, written once to run against any `EntryStore`. Verify that the contract test passes against the fake.
- [x] 2.4 Tests, then implement `entryListState()` with the list title and the empty-state kind (unread, read or starred). Verify the tests for each empty state and the title.

## 3. Domain: state changes and sync (`:domain`)

- [x] 3.1 Tests, then implement `PendingOp(itemId, kind, value, createdAt)`, plus `EntryStore.setRead` and `setStarred`, which keep the latest value per (item, kind), in the fake. Verify the "State change queue" scenarios, including read-then-unread and read-and-starred.
- [x] 3.2 Tests, then implement the `MarkRead`, `MarkUnread` and `SetStarred` use cases with their `onChanged` hook. Verify that each returns false for an unknown item, and that `onChanged` runs only after a change.
- [x] 3.3 Tests, then implement `StateChangePusher` (replacing `ReadMarkPusher`): up to four requests in the order read, unread, star, unstar; after each confirmed request, remove exactly the ops it sent; stop at the first failure. Verify the tests for partial failure and for "Change made while a delivery is under way".
- [x] 3.4 Tests, then extend `reconcile()`: folders, and the union of unread, recent and starred items merged by id. Pending values override the server's for their kind. Items with a pending op are never deleted, and items outside the window are deleted. Verify a test for each "Entry sync" and "Feed and folder sync" scenario.
- [x] 3.5 Tests, then extend `NewsService` (`folders`, `recentItems(limit)`, `starredItems`, `markUnread`, `star`, `unstar`) in the scripted fake, and the `SyncEngine` order: push, folders, feeds, unread, recent, starred, apply. Verify the tests that a failed push fetches nothing and that a failed download leaves the store unchanged.
- [x] 3.6 Tests, then implement `ReaderSettings`, `SettingsStore` (with a fake) and `resolveLists()`, called by `SyncEngine` after apply. Verify the tests that a vanished folder or feed in `appList` or in a widget's list becomes `All` with the same state, and the test for the reset on logout (design §5).
- [x] 3.7 Update `doc/architecture.adoc` (modules, sync data flow, the state change queue) and `doc/nextcloud.adoc` (sync order, reconciliation). Verify that both render without warnings.

## 4. Domain: entry pager and immersive mode (`:domain`)

- [x] 4.1 Tests, then implement `EntryPagerSession`: a snapshot taken from `entryIds(list)`, with a fallback to `[itemId]`; the start index; `onSettled(page)`, which marks read unless the item is kept unread; and `onMarkUnread`. Split `OpenEntry` into `LoadEntry` and the session's mark-read decision. Verify the tests for every "Swipe between entries" and "Mark read on open" scenario.
- [x] 4.2 Tests, then implement the `ImmersiveMode` state machine (Off, Hidden, Shown × Toggle, TapContent, Scroll, Leave). Verify a test for each of the 12 (state, event) pairs, the ignored ones included, and for the start state from the preference.
- [x] 4.3 Tests, then extend `widgetState()` with the widget's `EntryList`, title, empty kind and star markers. Verify the tests for the home-widget "Widget states" and "Header name" scenarios.
- [x] 4.4 Add the entry pager and immersive-mode state machines to `doc/architecture.adoc` as Mermaid diagrams, and replace "runs `OpenEntry` once" in the entry view section of `doc/android.adoc` with `LoadEntry` and the session's mark-read decision. Verify that both render without warnings.

## 5. Nextcloud client (`:nextcloud`)

- [x] 5.1 Tests against MockWebServer, then implement `GET /folders` and its DTO, and `toItems()` keeping `unread`. Verify that deserialization tests cover folders and read items.
- [x] 5.2 Tests against MockWebServer, then implement the item requests for recent (`type=3&getRead=true&batchSize=200`) and starred (`type=2&getRead=true&batchSize=-1`) items. Verify that the tests assert the exact query parameters.
- [x] 5.3 Tests against MockWebServer, then implement `POST /items/{unread,star,unstar}/multiple` with `{"itemIds":[…]}`, using the same error mapping as `read`, and send `read/multiple` with `POST` too if the MVP still sends `PUT` (v1-3 routes these four only for `POST`). Verify that the tests assert `POST`, the path and the body for all four, and the 401 mapping.
- [x] 5.4 Update `doc/nextcloud.adoc` with the new requests. Verify that it renders without warnings.

## 6. Persistence (`:data`)

- [x] 6.1 Tests on Robolectric, then implement Room schema 2: the `folders` table, `pending_ops` keyed by `(itemId, kind)`, the item indexes, and the manual `MIGRATION_1_2` (design §11). Verify that a `MigrationTestHelper` test shows a queued READ in schema 1 as a queued `(READ, 1)` in schema 2, and that `2.json` is exported.
- [x] 6.2 Tests, then implement the parameterized list query, `entryIds(list)`, `unreadCounts()`, `folders()`, `setRead`/`setStarred` (flag and op in one transaction) and the extended `apply(plan)` in `RoomLocalStore`. Verify that the shared entry-filters contract test passes against Room.
- [x] 6.3 Tests, then implement the DataStore-backed `SettingsStore` (JSON in `noBackupFilesDir/settings.json`). Verify the defaults when the file is missing, the round trips for `appList`, `immersive` and `widgetLists`, and the removal of one widget's entry.
- [x] 6.4 Update `doc/database.adoc`: the schema 2 diagram, the migration, the queries, and the life of an entry now that read entries are kept. Verify that it renders without warnings.

## 7. App wiring and background work (`:app`)

- [x] 7.1 Tests, then wire the new stores, the use cases and `StateChangePusher` in `AppContainer`. Rename `PushReadsWorker` to `PushChangesWorker` (unique work `"push-changes"`), and make the factory map the old class name too. Verify the work-testing tests that a star while online enqueues the push, and that a queued old-name request runs.
- [x] 7.3 Update the wiring and background work sections of `doc/android.adoc`: the new stores and use cases in `AppContainer`, `PushChangesWorker`, `"push-changes"` and `StateChangePusher` in place of `PushReadsWorker`, `"push-reads"` and `ReadMarkPusher`, and `EntryRoute(itemId, list)` with the row and header deep links. Verify that it renders without warnings.
- [x] 7.2 Tests, then route `EntryRoute(itemId, list)`, and the widget deep links for row and header (design §10). Verify Robolectric navigation tests that Back from a row deep link leads to the app's list, and that a header deep link sets `appList`.

## 8. App UI (`:app`)

- [x] 8.1 Tests, then implement the entry list's drawer, filter control, list title and row styles, and the empty states for each filter, in `EntryListScreen` and its ViewModel. Verify the Compose UI tests for every new entry-list scenario, including the remembered list after the ViewModel is recreated.
- [x] 8.2 Tests, then implement the entry pager (`HorizontalPager`, `beyondViewportPageCount = 0`, `SavedStateHandle` snapshot) in place of the single entry screen. Verify the Compose UI tests: swipe to the next and previous entry, the end of the list, and that only the settled page is marked read.
- [x] 8.3 Tests, then implement the top-bar actions: star/unstar, mark unread, share (`ACTION_SEND` chooser) and open in browser. Hide share and open in browser when there is no link. Verify the Compose UI tests for each action and the Robolectric intent assertions.
- [x] 8.4 Tests, then implement immersive mode on top of `ImmersiveMode`: toggle, tap to show, hide on scroll, and bars restored on leave. Verify the Robolectric tests of the `WindowInsetsControllerCompat` calls, and the Compose test that a tap on a link opens it without toggling the bars.
- [x] 8.5 Update `doc/architecture.adoc` (the screens, the transition table and the completeness check) and the screens section of `doc/android.adoc` (the drawer, the filter control, the entry pager, the entry view actions, immersive mode). Verify that both render without warnings.

## 9. Widgets (`:app`)

- [x] 9.1 Tests, then implement `WidgetConfigActivity`: the state and source choice, all unread preselected on placement and the current list on reconfiguration, `RESULT_OK` also on cancel with nothing stored, and only "All feeds" while logged out. Add `android:configure` and `widgetFeatures="reconfigurable"` to `widget_info.xml`. Verify the Robolectric tests for choose, cancel on placement (all unread), cancel on reconfiguration (current list kept) and logged out.
- [x] 9.2 Tests, then make `NextRssWidget` per instance: the `appWidgetId`, the stored list (all unread by default), the header title and the star markers. `onDeleted` removes the instance's settings. Verify the glance-appwidget-testing tests for two instances with different lists.
- [x] 9.3 Update the widget sections of `doc/architecture.adoc` and `doc/android.adoc`: one list per instance instead of the shared `container.widgetState`, the configuration activity, and `onDeleted`. Verify that both render without warnings.

## 10. Visual design (Claude Design)

- [ ] 10.1 Hand the phase 2 brief to Claude Design: the inventory rows for phase 2 plus the drawer with counts, the filter control, immersive mode and the widget configuration screen. Verify that the brief covers every new surface and state in the specs.
  - [x] The brief is [design-brief.md](design-brief.md), with a table of where each spec is covered.
  - [ ] Still open: hand it to Claude Design.
- [ ] 10.2 Apply the phase 2 handoff to the new screens and states. Verify that the existing Compose UI and Glance tests still pass, and that screenshots of every new state match the handoff.

## 11. Integration verification

- [x] 11.1 Run `./gradlew ktlintCheck detekt lint coverageReports :app:assembleDebug :app:assembleDebugAndroidTest` and `./gradlew connectedDebugAndroidTest` on the API 37 emulator. Verify that all pass, and that the new `:domain` and `:nextcloud` code is covered on its lines and branches.
- [ ] 11.2 On the Pixel 10a, update over the MVP build with read-marks queued offline. Verify that the migration keeps them, and that they arrive on the server after the next sync.
- [ ] 11.3 On the Pixel 10a against the user's instance: read, star, unstar and mark unread an entry, and confirm each in the Nextcloud web UI. Star an entry in the web UI, refresh, and confirm that it appears under Starred on the phone.
- [x] 11.4 On the Pixel 10a, swipe through a folder list in immersive mode. Verify that the edge back gesture still works, that the system bars come back after leaving, and that the swiped entries are read on the server.
  - The edge back gesture took two swipes; fixed with `BEHAVIOR_DEFAULT` and confirmed from both edges.
- [ ] 11.5 On the Pixel 10a, place two widgets (all unread, and one feed's starred), reconfigure one from the launcher, open the settings of the other and cancel, and remove that feed in Nextcloud and refresh. Verify that each widget shows its own list, that cancelling kept the list, and that the removed feed's widget falls back to all feeds with Starred kept.
  - [x] Confirmed with Nova Launcher: two widgets show their own lists, the settings open from the launcher, a new choice is applied, cancelling keeps the list, and a removed widget forgets it.
  - [ ] Still open: remove the feed in Nextcloud, and check that its widget falls back to all feeds with Starred kept.

## Workflow follow-up

- Archive this change after the project's review requirements are satisfied. It must be archived after `add-mvp-reader`.
