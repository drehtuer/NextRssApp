# Tasks

Test-first throughout: in every "tests → implement" pair, the tests are written from the spec scenarios first and seen failing before the implementation is written. All Gradle commands run in the devcontainer via `devcontainer exec --workspace-folder . ./gradlew …` (design.md §15).

The documentation in `doc/` (linked from the README) is kept in sync with the code: a task that changes behaviour, a state machine, a screen transition, a request or the database schema updates the matching document in the same change.

## 1. Build environment and project setup

- [x] 1.1 Install the devcontainer CLI on the host (`npm install -g @devcontainers/cli`, with the user's approval); verify `devcontainer --version` prints a version
- [x] 1.2 Add `.devcontainer/devcontainer.json` using `ghcr.io/drehtuer/android-emulator:latest@sha256:<digest>`, `remoteUser: builder`, `--device=/dev/kvm`, the shared `gradle-cache` and `android-user` volumes and `postStartCommand: sudo host-access`; verify `devcontainer up --workspace-folder .` starts and `devcontainer exec --workspace-folder . java -version` reports JDK 21
- [x] 1.3 Create the Gradle build (wrapper, Kotlin DSL, version catalog) with modules `:domain` and `:nextcloud` (Kotlin/JVM, JDK 21 toolchain), `:data` (Android library) and `:app` (Android application, `compileSdk`/`targetSdk` 37 from the image's platforms, high `minSdk`); verify `./gradlew assembleDebug` succeeds in the devcontainer
- [x] 1.4 Add the approved dependencies (design.md §2) to the modules they belong to, and the test stack (JUnit 5, coroutines-test, MockWebServer, Robolectric, Compose UI test, glance-appwidget-testing, work-testing, AndroidX Test); verify a trivial test in each module passes with `./gradlew test`
- [x] 1.5 Verify the module boundary: `:domain` and `:nextcloud` have no Android dependency on their classpath; verify `./gradlew :domain:dependencies :nextcloud:dependencies` lists no `android`/`androidx` artifacts
- [x] 1.6 Configure JaCoCo per module (JVM plugin for `:domain`/`:nextcloud`, `enableUnitTestCoverage` and `isIncludeNoLocationClasses` for `:data`/`:app`, exclusions limited to generated code per design.md §14) and the root task `coverageReports`; verify it writes a line- and branch-coverage XML report for each of the four modules
- [x] 1.7 Add `.github/workflows/build.yml` running in `container: ghcr.io/drehtuer/android:latest@sha256:<digest>` with setup-gradle, a Robolectric cache, and `./gradlew coverageReports :app:assembleDebug :app:assembleDebugAndroidTest`; verify the workflow passes on a pull request
- [x] 1.8 Add the GPLv3 `LICENSE`, the license notice in the README, `network_security_config.xml` without cleartext, disabled backup, and `BuildConfig` fields for `versionName`, `versionCode` and the repository URL; verify the merged manifest and that `BuildConfig` values are readable in a unit test
- [x] 1.9 Add `.claude/CLAUDE.md` with the project's working rules (test-first, every public function tested, logic stays in `:domain`, Android-facing classes stay thin, exhaustive state machine tests, builds only through the devcontainer); verify it is consistent with design.md §14 and §15
- [x] 1.10 Add the `testFixtures` source set to `:domain` for shared fakes; verify `:data` and `:app` test source sets can use a placeholder fake

## 2. Domain: content parsing (`:domain`)

- [x] 2.1 Tests → implement the `ContentBlock` model and the Jsoup-based HTML → blocks parser (paragraphs, headings, emphasis, lists, quotes, links as spans; script/style/iframe/forms dropped); verify all parser tests pass and branch coverage of the parser is complete
- [x] 2.2 Tests → implement URL handling: resolve relative and protocol-relative URLs against the item URL, rewrite `http://` image URLs to `https://`; verify the tests for the entry-view "HTTPS-only image loading" scenario pass
- [x] 2.3 Tests → implement enclosure handling (image enclosure added as Image block unless already in the body, other types as AttachmentLink); verify the tests for the entry-view "Image attachments" scenarios pass
- [ ] 2.4 Add fixtures of real item bodies exported from the user's Nextcloud News instance (including several webcomic feeds) and fixture tests asserting the expected blocks; verify every fixture parses without exceptions

## 3. Domain: account and login (`:domain`)

- [x] 3.1 Tests → implement server URL normalization and validation (missing scheme → `https://`, other schemes rejected); verify the tests for the nextcloud-auth "Server URL entry" scenarios pass
- [x] 3.2 Define the `LoginFlowService`, `CredentialStore` and `SecretCipher` interfaces and their fakes in `testFixtures`; verify the fakes compile and are usable from tests
- [x] 3.3 Tests → implement the login state machine (idle → initiating → waiting for browser → polling on resume → success / not finished / expired / error, plus retry and reopen) with one test per (state, event) pair; verify the exhaustive test matrix passes and no poll happens before the resume event
- [x] 3.4 Tests → implement the logout use case (best-effort push, revoke app password, clear credentials and stores; offline path requires confirmation and warns about unsent read-marks); verify the tests for both nextcloud-auth logout scenarios pass
- [x] 3.5 Tests → implement the account state model (logged out, logged in, needs reconnect) and its transition on authentication failure; verify the tests for the "Rejected credentials" scenario pass

## 4. Domain: sync (`:domain`)

- [x] 4.1 Define the `NewsService`, `EntryStore` and `PendingOpStore` interfaces, domain models (Feed, Item, PendingOp, SyncPlan, SyncResult) and in-memory fakes in `testFixtures`; verify the fakes pass a contract test that later also runs against the Room implementations
- [x] 4.2 Tests → implement the mark-read use case (item leaves the unread set, READ op queued, replacing any existing op for the item); verify the tests pass
- [x] 4.3 Tests → implement the push step (send queued READ ops, delete on success, keep on failure); verify tests for success, partial queue and failure
- [x] 4.4 Tests → implement reconciliation as a pure function producing a `SyncPlan` (new, updated, read elsewhere, purged, locally read but unconfirmed, feed renamed, feed unsubscribed); verify each feed-sync scenario has a passing test
- [x] 4.5 Tests → implement `SyncEngine` (push → feeds → items → plan applied via `EntryStore`; abort without fetching if push fails; error classification into connectivity / authentication / other); verify the tests for the feed-sync "Read-marks delivered first" and "Sync failure feedback" scenarios pass
- [x] 4.6 Tests → implement entry list ordering (`pubDate DESC, id DESC`) and the empty-title placeholder as domain rules; verify the entry-list ordering scenario test passes

## 5. Nextcloud client (`:nextcloud`)

- [ ] 5.1 Tests → implement serializable DTOs for News API v1-3 feeds and items and Login Flow v2 responses, and their mapping to domain models; verify deserialization tests with sample JSON captured from the user's instance pass
- [x] 5.2 Tests → implement the OkHttp client (Basic-auth interceptor, no HTTP cache, HTTPS only) and the Retrofit `NewsService` (`GET /feeds`, `GET /items?type=3&getRead=false&batchSize=-1`, `POST /items/read/multiple`); verify MockWebServer tests for paths, auth header and request body
- [x] 5.3 Tests → implement `LoginFlowService` (initiate, poll returning 200 / 404 / expired) and app password revocation (`DELETE /ocs/v2.php/core/apppassword` with `OCS-APIRequest: true`); verify MockWebServer tests for each response
- [x] 5.4 Tests → implement error mapping (401 → authentication, timeouts and unreachable host → connectivity, TLS failure → connectivity without retrying over HTTP, other codes → server error); verify MockWebServer tests for each case

## 6. Persistence (`:data`)

- [x] 6.1 Tests → implement Room entities, DAOs and database (schema version 1, exported) for `feeds`, `items`, `pending_ops`; verify Robolectric in-memory tests and that the exported schema JSON is generated
- [x] 6.2 Tests → implement `EntryStore` and `PendingOpStore` on Room, applying a `SyncPlan` and the mark-read change each in one transaction; verify the domain contract tests from 4.1 pass against the Room implementations
- [x] 6.3 Tests → implement `CredentialStore` on DataStore using `SecretCipher`; verify Robolectric tests with the fake cipher for round-trip, clearing and that the stored bytes are not the plaintext password
- [x] 6.4 Tests → implement the Android Keystore `SecretCipher` (AES-GCM key in the Keystore) as a thin adapter; verify an instrumented test on the emulator for encrypt/decrypt round-trip and key persistence

## 7. App wiring and background work (`:app`)

- [x] 7.1 Implement `AppContainer` wiring `:domain`, `:nextcloud` and `:data`; verify a Robolectric test that the container builds all use cases
- [x] 7.2 Tests → implement `SyncWorker` (calls `SyncEngine`, maps the result to success/failure) enqueued as unique work `"sync"` with `KEEP`, and `PushReadsWorker` as unique work `"push-reads"` with a network constraint; verify work-testing tests that a second sync request does not start a second sync and that push-reads waits for the network constraint
- [x] 7.3 Tests → implement `SyncController` exposing sync progress and last error from `WorkInfo`, and triggering the initial sync after login; verify tests that the app and widget observers see the same state

## 8. App UI with Material 3 defaults (`:app`)

- [x] 8.1 Tests → implement `MainActivity` (edge-to-edge) and navigation (Login, EntryList, EntryView/{itemId}, Settings, Licenses; start destination by account state; deep link into EntryView with EntryList below); verify Robolectric navigation tests and an instrumented deep-link test on the emulator
- [x] 8.2 Tests → implement the Login screen and its ViewModel for every state of the login state machine (resume-triggered poll via lifecycle); verify Compose UI tests for each state and, on the Pixel 10a, a complete login against the user's instance
- [x] 8.3 Tests → implement the Entry list screen and ViewModel (rows with title and feed, placeholder title, pull-to-refresh, empty state, sync error, reconnect prompt, settings action); verify Compose UI tests for each entry-list scenario
- [x] 8.4 Tests → implement the Entry view screen and ViewModel (header with localized date and optional author, block renderer with side padding, Coil without disk cache with placeholder and failure indicator, links to browser, attachment links, mark read on open, missing-entry handling); verify Compose UI tests for each entry-view scenario and, on device, that an opened entry is read on the server
- [x] 8.5 Tests → implement the Settings screen (server URL, login name, logout with confirmation, version, repository link) and the Licenses screen (GPLv3 notice and third-party licenses, generated or hand-maintained per design.md Open Questions); verify Compose UI tests for each app-settings scenario

## 9. Home-screen widget (`:app`)

- [x] 9.1 Tests → implement the Glance widget content (scrolling list with title and feed, row limit, empty state, logged-out state); verify glance-appwidget-testing tests for each state
- [x] 9.2 Tests → implement the header refresh button (`ActionCallback` enqueuing `"sync"`, progress and failure indicators from `SyncController`); verify tests that the callback enqueues unique work and the header reflects each sync state
- [x] 9.3 Tests → implement row taps (intent with item id into EntryView) and widget updates after sync and after mark-read; verify tests for the intent contents and the update trigger
- [ ] 9.4 Add the widget preview and size configuration; verify on the Pixel 10a that the widget picker shows the preview, small and large sizes work, refresh updates the list, a tapped entry opens with Back leading to the list, and the read entry disappears from the widget

## 10. Visual design (Claude Design)

- [x] 10.1 Hand the screen inventory in design.md §13 (all phases, tagged by phase) to Claude Design as the design brief; verify the brief covers every surface and state in the inventory
- [x] 10.2 Apply the [design handoff](handoff/README.md) to phase 1 — theme (colors, typography, shapes) and component styling of Login, Entry list, Entry view, Settings, Licenses and the widget; verify the existing Compose UI and Glance tests still pass and screenshots of every phase 1 state match the handoff
- [x] 10.3 Add the launcher icon and widget preview from the [design handoff](handoff/README.md); verify on device

## 11. Integration verification

- [ ] 11.1 Run `./gradlew coverageReports lint` in the devcontainer and review line and branch coverage per module; verify no hand-written class in `:domain` or `:nextcloud` is below the coverage the user sets for SonarCloud, and that uncovered code in `:data`/`:app` is limited to thin adapters
- [x] 11.2 Run `./gradlew connectedDebugAndroidTest` against the API 37 ATD emulator in the devcontainer; verify all instrumented tests pass
- [x] 11.3 On the Pixel 10a against the user's instance: log in, sync, read an entry from the app and one from the widget, confirm both are read in the Nextcloud web UI; read an entry in the web UI, refresh, confirm it disappears on the phone
- [ ] 11.4 Offline round trip on the Pixel 10a: read entries in airplane mode, restart the app, go online, refresh; confirm the reads arrive on the server and the entries do not reappear
- [ ] 11.5 Revoke the app password in Nextcloud settings, refresh; confirm the reconnect prompt appears and logging in again works

## Carried over

Checked on the Pixel 10a against the user's instance on 2026-12-22: login, sync, reads from the app and the widget arriving on the server, reads made in the web UI disappearing after a refresh, and logout with the widget's logged-out state. The open tasks above (2.4, 5.1, 9.4, 11.1, 11.4, 11.5) are carried over to `add-reader-usability`, section "0. Carried over from add-mvp-reader", so that this change can be archived before phase 2 builds on its specs. For 9.4, the widget picker shows no preview on the Pixel 10a, and the sizes, the refresh, Back from a tapped entry and the removal of a read entry from the widget are not checked yet; 0.3 carries all of them.

## Workflow follow-up

- Configure SonarCloud (project, token, `sonar` step in `build.yml`, `sonar.coverage.jacoco.xmlReportPaths` pointing at the `coverageReports` outputs) when the user sets it up.
- Before phase 4: run the webcomic survey (SQL against the News tables on the user's instance, as discussed during exploration) to decide per-feed display modes.
- Before phase 3: check the units of `lastModified` returned by `/items/updated` on the user's instance.
- Archive this change after the project's review requirements are satisfied.
