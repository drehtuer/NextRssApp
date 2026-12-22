# Design

## Context

The repository is empty apart from a README and a CI review workflow; this change creates the app. Motivation and scope are in `proposal.md`; behavior is defined in the specs under `specs/`.

Constraints that shape the approach:

- **Nextcloud News is the source of truth.** The server fetches and parses all RSS/Atom feeds; the app only consumes the News REST API (v1-3, JSON). The app never parses RSS or Atom itself.
- **Single target device:** Pixel 10a on Android 17. No legacy Android versions need to be supported.
- **Self-hosted, latest Nextcloud,** fully controlled by the user (version and database), so API behavior can be verified directly against the live instance.
- **No disk caching and no scheduled work in this phase.** Later phases add both (see roadmap in `proposal.md`), so the design keeps seams for them without implementing them.
- **Visual design comes later** from Claude Design, based on this document. The MVP must be buildable and testable before the final look exists.

## Goals / Non-Goals

**Goals:**

- A layered structure in which the later phases (image store, scheduled sync, star/filters, per-feed config, comic view) extend existing components rather than replacing them.
- A sync model that is simple and provably correct for the unread set, including read state changed on other devices.
- Native content rendering from day one, so the phase 5 comic view builds on the same content model.
- A screen inventory for all phases that can serve as the brief for Claude Design.

**Non-Goals:**

- Incremental sync (`/items/updated`) — the MVP replaces the unread set on each sync; incremental sync can come with scheduled sync in phase 3.
- Storing read entries locally — only unread entries are kept until filters arrive in phase 2.
- A log view and detailed feed/parser error handling (deferred, not yet assigned to a phase).
- Multiple accounts.

## Decisions

### 1. Architecture: four modules, core logic on the plain JVM

```text
  +----------------------------------------------------------------------+
  | :app  (Android application)                                          |
  |  Compose UI, ViewModels (thin), Glance widget,                       |
  |  Workers (thin: call SyncEngine), AppContainer (manual DI)           |
  +-----------+------------------------------------------+---------------+
              |                                          |
              v                                          v
  +-----------------------------+          +-----------------------------+
  | :data  (Android library)    |          | :nextcloud  (Kotlin/JVM)    |
  |  Room stores, DataStore,    |          |  Retrofit/OkHttp NewsApi,   |
  |  Keystore cipher adapter    |          |  Login Flow v2 client,      |
  |                             |          |  auth interceptor, errors   |
  +--------------+--------------+          +--------------+--------------+
                 |  implement interfaces of                |
                 v                                         v
  +----------------------------------------------------------------------+
  | :domain  (Kotlin/JVM, no Android)                                    |
  |  content parser (Jsoup -> ContentBlock), URL normalization           |
  |  login state machine, SyncEngine (push -> feeds -> reconcile)        |
  |  mark-read / logout use cases, sync status model                     |
  |  interfaces: EntryStore, PendingOpStore, CredentialStore,            |
  |              NewsService, LoginFlowService, SecretCipher             |
  +----------------------------------------------------------------------+
```

- **`:domain`** is a `kotlin("jvm")` module. It holds all behavior: what to sync, how to reconcile, which login state follows which event, how HTML becomes blocks. It cannot import `android.*`, so the rule "core logic is testable without Android" is enforced by the compiler. Its only third-party dependencies are Jsoup and kotlinx.coroutines.
- **`:nextcloud`** is also a JVM module: the HTTP side (Retrofit, OkHttp, kotlinx.serialization) implementing `NewsService` and `LoginFlowService` from `:domain`. Kept separate so `:domain` does not depend on networking libraries, while the whole API layer is still tested on the JVM against MockWebServer.
- **`:data`** is an Android library: Room implementations of the stores, DataStore for account data, and the Android Keystore `SecretCipher`. It contains no decisions, only persistence of what `:domain` computed.
- **`:app`** contains Compose screens, Glance widget, WorkManager workers and wiring. ViewModels and workers are thin adapters that call `:domain` use cases and expose their `StateFlow`s.

Module names follow NextAlarmApp (`:domain`, `:data`, `:app`) so the user's repositories share one layout.

Dependency injection is done by hand (an `AppContainer` on the `Application`); Hilt would add an annotation processor and generated code that dilutes coverage, for a graph of about fifteen objects.

*Alternatives:* a single `:app` module with packages (Android imports could leak into core logic unnoticed; everything would need Robolectric to test); three modules with the HTTP client inside `:domain` (one module fewer, but `:domain` would depend on networking libraries); Hilt (see above).

### 2. Library stack

| Concern | Library | License |
| --- | --- | --- |
| HTTP / TLS | OkHttp | Apache-2.0 |
| REST client | Retrofit + kotlinx.serialization converter | Apache-2.0 |
| JSON | kotlinx.serialization | Apache-2.0 |
| HTML parsing | Jsoup | MIT |
| Image loading | Coil 3 (OkHttp network) | Apache-2.0 |
| UI | Jetpack Compose, Material 3, Navigation Compose | Apache-2.0 |
| Storage | Room, DataStore | Apache-2.0 |
| Background work | WorkManager | Apache-2.0 |
| Widget | Glance | Apache-2.0 |
| Tests | JUnit 5, kotlinx-coroutines-test, OkHttp MockWebServer, Robolectric, Room in-memory, Compose UI test, glance-appwidget-testing, work-testing, AndroidX Test (instrumented) | EPL-2.0 / Apache-2.0 / MIT (test-only, not distributed) |
| Coverage | JaCoCo (Gradle plugin and AGP `enableUnitTestCoverage`) | EPL-2.0 (build-only) |

All distributed libraries are compatible with GPLv3. Approved by the user during exploration.

### 3. Login: Nextcloud Login Flow v2, polled on resume

```text
  User enters URL --> normalize (add https://, reject http://)
        |
        v
  POST {server}/index.php/login/v2  --> { login: <url>, poll: { token, endpoint } }
        |
        v
  open <login url> in the phone's browser; app goes to background
        |
        :   (no requests while the browser is in front)
        v
  app returns to foreground (lifecycle ON_RESUME)
        |
        v
  POST {poll.endpoint} token=<token>
        |
   +----+-----------------+----------------------+
   | 200                  | 404                  | other / expired
   v                      v                      v
  { server, loginName,   "not finished":        "expired / failed":
    appPassword }         check again |          start over
   store, initial sync    reopen browser
```

The poll state (token, endpoint, login URL) is kept in the login ViewModel's `SavedStateHandle`, so it survives process death while the browser is open. The browser is launched as a normal `ACTION_VIEW` intent so the user's default browser and its existing Nextcloud session are used. A Custom Tab would also work, but the user asked for the phone's browser.

The `server` value returned by the poll is used for all later requests (it can differ from what was typed, e.g. a trailing path). Polling happens on every resume while the login screen is waiting, and when the user presses "check again".

*Alternative:* poll in the background every few seconds while the browser is open — rejected; the user explicitly wants no server access until the app has focus again.

### 4. Credential storage: Keystore-wrapped secret in DataStore

`:domain` defines `SecretCipher` (`encrypt(bytes)` / `decrypt(bytes)`) and `CredentialStore`. In `:data`, the Keystore-backed `SecretCipher` is a deliberately tiny adapter, because the Android Keystore is not available under Robolectric; the credential store around it is tested with a fake cipher on Robolectric, and the Keystore adapter itself in an instrumented test.

The app password is encrypted with an AES-GCM key held in the Android Keystore and stored, together with server URL and login name, in a DataStore file in app-private storage. `EncryptedSharedPreferences` (androidx.security-crypto) is deprecated and is not used. The app is excluded from cloud backup (`allowBackup=false` / data extraction rules) so the secret never leaves the device.

Requests authenticate with HTTP Basic (`loginName:appPassword`) via an OkHttp interceptor. A `401` from any request marks the account as "needs reconnect", which the UI and widget observe.

Logout: flush `pending_ops` (best effort) → `DELETE /ocs/v2.php/core/apppassword` with header `OCS-APIRequest: true` → clear DataStore, Room and WorkManager work → update widget.

### 5. HTTPS only

- Login accepts only `https://`; a missing scheme becomes `https://`.
- `network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally (the Android default, stated explicitly).
- Image URLs with `http://` are rewritten to `https://` before loading (Coil mapper); if that fails, the failure indicator is shown.
- Certificates: the instance uses a publicly trusted certificate, so the system trust store is enough. No custom trust configuration, no certificate pinning.

### 6. Data model (Room)

```text
  feeds                      items                          pending_ops
  -----------------          ---------------------------    ------------------
  id        PK (server)      id          PK (server)        itemId   PK
  title                      feedId      -> feeds.id        op       READ
  url                        title                          createdAt
  faviconLink                author
  folderId                   url
                             pubDate     (epoch seconds)
                             body        (HTML)
                             enclosureMime
                             enclosureLink
                             unread      (always true in MVP)
                             starred     (stored, unused in MVP)
                             fetchedAt
```

- Server ids are used as primary keys; there is one account at a time, so no account column is needed.
- `pending_ops.op` is an enum with only `READ` in the MVP; phase 2 adds `UNREAD`, `STAR`, `UNSTAR`. One row per item, so a later op replaces an earlier one — this is where phase 2's cancellation (READ then UNREAD = nothing) plugs in.
- Marking an entry read deletes the item row locally and inserts the `pending_ops` row in one transaction. Deleting (rather than flagging) keeps the MVP's unread-only lists trivially correct; phase 2 changes this to an `unread` flag when the read filter needs read entries.
- `starred` and `folderId` are stored now so phases 2 and 4 don't need a data migration just to backfill them.
- List query: `ORDER BY pubDate DESC, id DESC` (id as a stable tie-breaker).

### 7. Sync: push queue, then replace the unread set

```text
  SyncWorker (unique work "sync", policy KEEP)
    1. PUSH   pending_ops(READ) --> POST /items/read/multiple {"itemIds":[...]}
              on 2xx: delete those pending_ops rows
              on failure: abort sync, keep queue, report error
    2. FEEDS  GET /feeds          --> upsert feeds; delete feeds not returned
                                      (cascade-deletes their items)
    3. ITEMS  GET /items?type=3&getRead=false&batchSize=-1
              --> in one transaction:
                  upsert returned items
                  delete local items not returned (read elsewhere or purged)
                  skip items whose id is in pending_ops (read locally, not yet confirmed)
    4. NOTIFY GlanceAppWidget.updateAll()
```

The decisions in steps 1–3 live in `:domain`'s `SyncEngine`: reconciliation is a pure function from (server feeds, server items, local item ids, pending op ids) to a `SyncPlan` (feeds to upsert/delete, items to upsert/delete). `:data` applies a `SyncPlan` in one Room transaction and makes no decisions of its own. `SyncWorker` in `:app` only calls `SyncEngine` and maps its result to WorkManager's success/retry/failure.

Replacing the whole unread set on each sync is the simplest way to be exactly right about "read on another device" and server-side purges, and it needs no `lastModified` bookkeeping. The cost is downloading all unread items every time; for a personal instance this is small. Incremental sync via `/items/updated?lastModified=` is the planned optimization once scheduled sync exists (phase 3); the open question about `lastModified` units is deferred to then.

Pushing first (step 1) guarantees that the item list fetched in step 3 already reflects the device's read-marks. If step 1 fails, the sync stops rather than fetching a list that would resurrect locally read entries.

**Single sync at a time:** sync is always enqueued as unique work `"sync"` with `ExistingWorkPolicy.KEEP`. The app list and the widget both observe that work's `WorkInfo` for progress and failure, so a sync started from either surface shows up in both.

**Prompt read-mark delivery:** marking an entry read also enqueues unique work `"push-reads"` (`APPEND_OR_REPLACE`, network constraint, expedited when allowed). This is a one-off upload triggered by the user's action, not scheduled sync. Without connectivity it waits for the network; it shares the push logic with step 1 of the sync.

*Alternatives:* incremental sync from the start (more state, an unverified timestamp unit, no MVP benefit); calling the API directly from the ViewModel on open (lost if the app is closed or offline — rejected in favor of the queue).

### 8. Content rendering: Jsoup → content blocks → Compose

```text
  item.body (HTML)
        |
        v  Jsoup parse + Safelist (drop script/style/iframe/forms)
  DOM
        |
        v  walk DOM
  List<ContentBlock>
     Paragraph(AnnotatedString)  -- bold/italic/links as spans
     Heading(level, AnnotatedString)
     ListItem(depth, ordered, AnnotatedString)
     Quote(List<ContentBlock>)
     Image(src, alt, title)       -- alt/title kept now for phase 4 alt-text option
     Rule
        |
        v  plus enclosure: Image block appended if image/* and not already in body;
        |                  otherwise an attachment link block
        v
  LazyColumn in the entry view, horizontal content padding on both sides
```

The parser lives in `:domain` and has no Android dependency, so it is unit-tested on the JVM against real item bodies. Blocks are computed when the entry is opened, not stored. Phase 5's comic view consumes the same `Image` blocks; phase 4's scrape mode produces them from a fetched page instead of the item body.

Links use `LinkAnnotation.Url`, opened via the system browser. Relative URLs are resolved against the item's `url`.

*Alternative:* WebView — faster to build, but gestures, image loading and caching cannot be controlled in the way phases 3 and 5 need; rejected by the user in favor of native rendering from the start.

### 9. Images: live loading, no disk cache

The app's single Coil `ImageLoader` is built with no disk cache, and its OkHttp client has no HTTP cache. The memory cache stays on, so scrolling within an open entry does not re-download images; leaving the entry view clears it, so reopening an entry loads its images again (entry-view "Reopening an entry"). Images are fitted to the content width with their aspect ratio kept; loading and failure states are explicit.

Phase 3 replaces "no disk cache" with an app-managed image store keyed by item id (Coil's own disk cache evicts by size, not by read/starred state, so it is not used for that).

### 10. Widget: Glance list with header refresh

- `GlanceAppWidget` reading the same Room query as the app list (`pubDate DESC, id DESC`), limited to a reasonable number of rows (e.g. 50).
- Header: app name and a refresh button; the button runs an `ActionCallback` that enqueues unique work `"sync"`. While that work is running, the button shows a progress state; after a failure, a small error indicator until the next successful sync.
- Row tap: `actionStartActivity` with an intent carrying the item id; `MainActivity` routes it through Navigation Compose into the entry view with the entry list underneath, so Back leads to the list.
- Updates: `updateAll()` after each sync and after each local read-mark.
- States: not logged in (tap opens login), empty, list.

### 11. App structure and navigation

```text
  MainActivity (single activity, Navigation Compose)
     |
     +-- Login       (start destination when no account)
     +-- EntryList   (start destination when logged in)
     |     +-- EntryView/{itemId}
     |     +-- Settings
     |           +-- Licenses
     +-- deep link from widget: EntryView/{itemId} on top of EntryList
```

The app uses edge-to-edge layout with insets applied; content keeps side padding so it never sits in the system back-gesture zones.

### 12. Build, version and license

- Gradle Kotlin DSL with a version catalog; Kotlin, Compose compiler plugin, KSP for Room.
- `compileSdk` / `targetSdk`: API 37 (Android 17), using a platform version present in the BuildContainers `android` image (37.0–37.2). `minSdk`: high (current Android only); the exact value is set during project setup.
- `versionName` / `versionCode` defined in Gradle and read via `BuildConfig` for the settings screen.
- `LICENSE` (GPLv3) at the repository root; the repository URL is a build-config constant.
- Third-party license list in the app: a static, generated-at-build or hand-maintained list rendered in the Licenses screen (see Open Questions).

### 13. Screen inventory (brief for Claude Design)

All phases are listed so the design can be made coherent up front. Only phase 1 is implemented in this change.

| Phase | Surface | Elements and states |
| --- | --- | --- |
| 1 | App icon | launcher icon, widget preview image |
| 1 | Login | server URL field, connect button; "waiting for browser" with check again / reopen browser; errors: not HTTPS, not a Nextcloud server, expired, connection failed |
| 1 | Entry list | top bar with settings action; rows (entry title, feed title); pull-to-refresh indicator; empty state; sync error message; "reconnect account" prompt |
| 1 | Entry view | header (title, feed, date, author); text blocks (paragraphs, headings, lists, quotes, links); image placeholder, loaded image, failure indicator; attachment link; side margins |
| 1 | Settings | account (server, login name), logout with confirmation dialog; version; repository link; license entry |
| 1 | Licenses | GPLv3 notice, third-party license list |
| 1 | Widget | header (name, refresh button, progress, error indicator); rows (title, feed); empty state; logged-out state; several sizes |
| 2 | Entry view | swipe between entries (affordance/transition), star/unstar, mark unread, share, open in browser |
| 2 | Entry list | filter control (unread / read / starred, per feed), starred and read row styles |
| 3 | Entry list / view | offline indicator, "available offline" marker, background sync status |
| 3 | Settings | sync interval |
| 4 | Feed settings | list of feeds; per-feed display mode (text, image from content, image from attachment, scrape with selector); config sync status |
| 4 | Entry view | alt-text display (below image or on long press); setting to enable it |
| 5 | Comic view | image-first layout, pinch zoom, pan, two-finger move, fit / actual-size toggle, alt text |
| 6 | Appearance settings | widget font size, color, opacity; reader font size and color; live previews |
| — | Log view (unassigned) | list of sync failures and feed download issues with time and detail |

Until the design is delivered, phase 1 screens are built with plain Material 3 defaults so that logic and tests can proceed; the design is then applied as a theme and layout pass.

### 14. Testing strategy: test-first, coverage from JVM and Robolectric

Implementation is test-first: for each unit of work, the tests are written from the spec scenarios first, seen failing, and then the code is written until they pass. Line and branch coverage are measured with JaCoCo and later analysed by SonarCloud, so coverage must be high in both.

```text
  layer          runs in                         counted for coverage   covers
  -------------  ------------------------------  --------------------   --------------------------
  JVM unit       android container               yes (JaCoCo XML)       :domain logic, parser, sync
                 (:domain, :nextcloud)                                  plan, state machine, API
                                                                        client, error mapping
  Robolectric    android container               yes (JaCoCo XML)       Room queries/transactions,
                 (:data, :app)                                          credential store (fake
                                                                        cipher), Compose screens,
                                                                        Glance content, workers
  instrumented   android-emulator container,     no                     Keystore cipher, real
                 /dev/kvm, API 37 ATD image                             SQLite, navigation and
                                                                        deep links
  on device      Pixel 10a, user's instance      no                     widget on the real launcher,
                                                                        browser login handoff,
                                                                        end-to-end sync
```

Rules:

- **Logic lives in `:domain`.** Android-facing classes (ViewModels, workers, Room DAOs, Glance callbacks, the Keystore adapter) are thin: they translate between Android APIs and `:domain` and contain no branching beyond that. This keeps the uncounted instrumented/on-device share of the code small.
- **Every public function has tests**; spec scenarios map to named tests.
- **The login state machine is tested exhaustively:** every (state, event) pair has a test, including pairs that must be ignored.
- **Fakes over mocks** for `:domain` interfaces (in-memory `EntryStore`, `PendingOpStore`, `CredentialStore`, scripted `NewsService`), shared via a `testFixtures` source set of `:domain` so `:data` and `:app` tests reuse them.
- **Coverage exclusions are limited to generated code** (Room `_Impl` classes, `BuildConfig`, Compose `@Preview` functions, kotlinx.serialization serializers). Hand-written code is not excluded to reach a number.
- Robolectric-loaded classes are included in JaCoCo (`isIncludeNoLocationClasses = true`, excluding `jdk.internal.*`), as in NextAlarmApp.
- A root task **`coverageReports`** runs all unit tests and writes one JaCoCo XML report per module (`:domain`/`:nextcloud` via `jacocoTestReport`, `:data`/`:app` via `createDebugUnitTestCoverageReport`), so the SonarCloud step added later only needs `sonar.coverage.jacoco.xmlReportPaths` pointing at them.

*Alternatives:* counting instrumented coverage (`createDebugAndroidTestCoverageReport`) — requires an emulator in CI and merging reports; deferred, since the JVM and Robolectric layers are designed to carry the coverage. Mocking libraries (MockK) — not needed while all collaborators are interfaces with simple fakes; can be added if a case needs it.

### 15. Build environment: BuildContainers devcontainer

All builds and tests run in the shared images from the BuildContainers repository, both locally and in CI, so a CI failure reproduces locally with the same command.

- **`.devcontainer/devcontainer.json`** uses `ghcr.io/drehtuer/android-emulator:latest@sha256:<digest>` (the `android` toolchain plus emulator and API 37 ATD system image), `remoteUser: builder`, `runArgs: ["--device=/dev/kvm"]`, the shared `gradle-cache` and `android-user` volumes, and `postStartCommand: sudo host-access`. `/dev/kvm` is available on the development host, so instrumented tests run in the container.
- **From the host** (including Claude Code), builds run through the devcontainer CLI: `devcontainer up --workspace-folder .` once, then `devcontainer exec --workspace-folder . ./gradlew <tasks>`. The CLI is installed once on the host with `npm install -g @devcontainers/cli`.
- **CI** (`.github/workflows/build.yml`) runs in `container: ghcr.io/drehtuer/android:latest@sha256:<digest>` — the same layers without the emulator — with `gradle/actions/setup-gradle`, a cache for Robolectric's runtime jars, and `./gradlew coverageReports :app:assembleDebug :app:assembleDebugAndroidTest`. The SonarCloud step is added when the user configures SonarCloud.
- Both digests are pinned and updated by Renovate together, as described in the BuildContainers README. No Gradle installation is needed in the image; the repository brings the Gradle wrapper.

*Alternative:* a project-specific `.devcontainer/Dockerfile` (as older sibling apps have) — duplicates the SDK on disk and can drift from CI; rejected in favor of the shared images.

## Risks / Trade-offs

- [Full unread download on every sync grows with the number of unread items] → Fine for a personal instance; incremental sync is planned for phase 3. `batchSize=-1` can be replaced by paging if needed.
- [A read-mark confirmed by the server but lost before the queue row is deleted (process killed)] → The mark is re-sent on the next push; marking an already read item read is idempotent on the server.
- [Entry read locally then re-fetched as unread before the push succeeds] → Step 3 skips items present in `pending_ops`, and sync aborts if the push fails.
- [Item HTML in the wild is messy (tables, nested inline images, iframes)] → Unsupported elements are dropped, not rendered broken; the parser is tested against real bodies from the user's instance; unusual cases are collected for the phase 4 feed survey.
- [`http://` image hosts without HTTPS fail] → Accepted by the HTTPS-only rule; the failure indicator makes it visible. The phase 4 survey will show whether any feeds are affected.
- [Widget tap opening an entry that a sync removed meanwhile] → Entry view handles a missing id by returning to the list with a message (spec: home-widget).
- [Expedited work quota or Doze delays the prompt read-mark push] → The queue guarantees delivery on the next sync at the latest.
- [Glance list scrolling and update timing differ between launchers] → Tested on the target Pixel launcher only, which is the stated target device.
- [Android Keystore is unavailable under Robolectric, leaving credential code uncovered] → Encryption sits behind `SecretCipher`; the Keystore adapter is a few lines tested on the emulator, everything else in the credential store is tested with a fake cipher.
- [Instrumented and on-device tests do not count toward SonarCloud coverage] → Logic is kept out of Android-facing classes (§14), so the uncounted code is small; Compose screens, Glance content and workers are covered by Robolectric tests.
- [Robolectric's Android runtime jars download outside Gradle and Maven Central rate-limits them] → Cache them in CI (as NextAlarmApp does); locally they persist in the container's home.
- [Two devcontainers sharing `gradle-cache` can block each other's Gradle lock] → Known BuildContainers limit; `./gradlew --stop` in the other container releases it.
- [UI built before the visual design exists may need rework] → Layout is kept in small composables with Material 3 theming so the design pass mainly replaces theme and component styling.

## Migration Plan

Not applicable — first release. Room starts at schema version 1 with exported schemas, so later phases can add migrations (e.g. the `unread` flag semantics in phase 2, the image store in phase 3).

## Open Questions

- ~~Third-party license screen: generated list or hand-maintained?~~ Decided: maintained by hand (`Licenses.THIRD_PARTY` in `:app`), so no additional library is needed; the GPLv3 text is the repository's `LICENSE`, copied into the app's assets at build time. The list has to be updated when a distributed dependency is added.
- Exact `minSdk` value — set at project setup; does not affect behavior on the target device.
