# Android adapter

Everything that touches Android lives in two modules. `:data` persists what `:domain` decided. `:app` wires the
modules together and provides the screens, the background work and the widget. Both are deliberately thin: they
translate between Android APIs and `:domain` and make no decisions of their own (see
[Architecture](architecture.md#modules)).

| Module | Classes | Covered here |
| --- | --- | --- |
| `:data` | `RoomLocalStore`, `NextRssDatabase` | [Database](database.md) |
| `:data` | `DataStoreCredentialStore`, `KeystoreSecretCipher` | [Credential storage](#credential-storage) |
| `:app` | `AppContainer`, `NextRssApplication` | [Wiring](#wiring) |
| `:app` | `SyncController`, `SyncWorker`, `PushReadsWorker`, `NextRssWorkerFactory` | [Background work](#background-work) |
| `:app` | `MainActivity`, `NextRssNavigation`, screens and ViewModels | [Screens](#screens) |
| `:app` | `NextRssWidget`, `NextRssWidgetReceiver`, `RefreshAction`, `WidgetUpdates` | [Widget](#widget) |

## Wiring

`AppContainer` builds the object graph by hand. It is created once per process by `NextRssApplication` and reached
from any `Context` through the extension `context.container`.

| Property | Type | Built from |
| --- | --- | --- |
| `account` | `Account` (`:domain`) | credential store |
| `localStore` | `RoomLocalStore` (`:data`) | database |
| `newsService` | `NewsService` (`:nextcloud`) | HTTP client, credentials of the current account |
| `loginFlowService` | `LoginFlowService` (`:nextcloud`) | HTTP client |
| `readMarks` | `ReadMarkPusher` (`:domain`) | local store, news service |
| `syncEngine` | `SyncEngine` (`:domain`) | read-marks, news service, local store; a `401` calls `account.authenticationFailed()` |
| `syncController` | `SyncController` | WorkManager, created on first use |
| `markRead` | `MarkRead` (`:domain`) | local store, clock; afterwards requests the read-mark delivery |
| `openEntry` | `OpenEntry` (`:domain`) | local store, HTML parser, `markRead` |
| `loginStateMachine` | `LoginStateMachine` (`:domain`) | clock |
| `logout` | `Logout` (`:domain`) | credential store, login service, read-marks, local store; afterwards `account.loggedOut()` and `syncController.clear()` |
| `entryListState`, `widgetState` | `Flow` | account state, unread entries, sync status |

The real container (`AppContainer.create`) uses:

| Dependency | Value |
| --- | --- |
| Coroutine scope | `SupervisorJob() + Dispatchers.IO`, lives as long as the process |
| Database | `NextRssDatabase.create(context)`, file `nextrss.db` |
| Credential store | `DataStoreCredentialStore` on `noBackupFilesDir/account.bin` with `KeystoreSecretCipher` |
| HTTP | one client from `NextcloudHttp.client()`, shared by Nextcloud requests and images |
| WorkManager | `WorkManager.getInstance(context)` |

Tests replace these: `TestApplication` (set for all Robolectric tests in `app/src/test/resources/robolectric.properties`)
builds the same container with an in-memory database, the fakes of `:domain`'s `testFixtures` and WorkManager's test
setup.

`NextRssApplication`:

- creates the container and starts two coroutines in its scope: loading the stored account, and redrawing the widget
  whenever `widgetState` changes;
- is WorkManager's `Configuration.Provider`, so the workers get their dependencies from the container through
  `NextRssWorkerFactory`. The default WorkManager initializer is removed in the manifest;
- is Coil's `SingletonImageLoader.Factory` for the [entry view's images](#entry-view).

## Manifest and platform settings

| Setting | Value | Purpose |
| --- | --- | --- |
| Permissions | `INTERNET` only | |
| `allowBackup` / `dataExtractionRules` | `false` / everything excluded from cloud backup and device transfer | The encrypted app password never leaves the device. |
| `networkSecurityConfig` | no cleartext, system CAs only | HTTPS only, enforced by the platform as well as by the [HTTP client](nextcloud.md#http-client). |
| Theme | `Theme.NextRss` (`android:Theme.Material.NoActionBar`) | The screens draw their own top bars; the activity draws edge to edge. |
| `icon` / `roundIcon` | `@mipmap/ic_launcher`, an adaptive icon with a monochrome layer | The launcher icon, also as a themed icon. See [Look](#look). |
| `MainActivity` | launcher, `singleTask`, `adjustResize` | A widget row opens the running app (`onNewIntent`) instead of a second copy. |
| `NextRssWidgetReceiver` | `APPWIDGET_UPDATE`, `@xml/widget_info` | The widget. |
| WorkManager initializer | removed | Configured by the application instead. |

## Credential storage

The server URL, login name and app password are stored in one encrypted file.

| Part | Implementation |
| --- | --- |
| File | `noBackupFilesDir/account.bin`, managed by DataStore (`DataStore<ByteArray>`) |
| Content | the encrypted credentials; an empty file means no credentials |
| Plaintext format | `DataOutputStream.writeUTF` of server URL, login name and app password, in this order |
| Encryption | `KeystoreSecretCipher`: AES-256-GCM, no padding, 128-bit tag; output is the 12-byte IV followed by the ciphertext |
| Key | alias `nextrss-credentials` in the Android Keystore, created on first use, never leaves the Keystore |

- `load()` returns `null` when the file is empty or cannot be decrypted, for example after the key was lost. The
  account is then `LoggedOut` and the user logs in again.
- `clear()` writes an empty file.
- Only one store may exist per file in a process; its scope lives as long as the process. A second DataStore on the
  same file is only possible after the first one's scope has completed, not merely been cancelled.
- The Keystore is not available under Robolectric. The cipher is therefore a few lines tested on the emulator
  (`KeystoreSecretCipherTest`), and the store around it is tested with `FakeSecretCipher`.

## Background work

There is no scheduled or periodic work. Two kinds of one-off work exist, both unique by name:

| Work | Started by | Policy | Constraint | Expedited |
| --- | --- | --- | --- | --- |
| `"sync"` (`SyncWorker`) | pull-to-refresh, widget refresh button, once after login | `KEEP`: a request while a sync is queued or running joins it | none: a sync without network fails at once and says so | yes, falls back to normal work when out of quota |
| `"push-reads"` (`PushReadsWorker`) | each entry marked read | `APPEND_OR_REPLACE` | network connected | yes, with the same fallback |

Worker results:

| Worker | Domain result | WorkManager result |
| --- | --- | --- |
| `SyncWorker` | `SyncResult.Success` | `success()` |
| `SyncWorker` | `SyncResult.Failure(error)` | `failure()` with output data `error` = `connectivity`, `authentication` or `server` (plus `status` for a server error); a sync is not retried, the user decides |
| `PushReadsWorker` | delivered | `success()` |
| `PushReadsWorker` | `Connectivity` | `retry()` with WorkManager's backoff |
| `PushReadsWorker` | `Authentication`, `Server` | `failure()`; the read-marks stay queued and go out with the next sync |

Both workers wait until the stored account is loaded, because a worker can start a fresh process (for example after
the widget's refresh button was pressed).

`SyncController.status` maps the `WorkInfo` of `"sync"` to the [sync status](architecture.md#sync-status) that the
entry list and the widget observe. `SyncController.clear()` cancels both kinds of work and prunes finished work; logout
calls it, so a new account starts without the old one's failure.

## Screens

`MainActivity` enables edge-to-edge and hosts `NextRssNavigation`, a Navigation Compose graph with type-safe routes. The
transitions are listed in [Architecture](architecture.md#screens-and-transitions).

| Route | Screen | ViewModel | ViewModel's job |
| --- | --- | --- | --- |
| `LoginRoute(serverUrl?)` | `LoginScreen` | `LoginViewModel` | runs `:domain`'s `LoginController`, keeps the state in `SavedStateHandle` (`LoginStateSaver`) |
| `EntriesRoute` | `EntryListScreen` | `EntryListViewModel` | exposes `container.entryListState`; refresh = `syncController.requestSync()` |
| `EntryRoute(itemId)` | `EntryScreen` | `EntryViewModel` | runs `OpenEntry` once, on `Dispatchers.Default` |
| `SettingsRoute` | `SettingsScreen` | `SettingsViewModel` | shows the account, runs `Logout`, holds the dialog |
| `LicensesRoute` | `LicensesScreen` | — | |

The screens are stateless composables that take a state and callbacks, so each state is tested on its own with the
Compose UI test on Robolectric. User-visible text is in `res/values/strings.xml`. Their look is described in
[Look](#look).

### Login

- A `LifecycleResumeEffect` sends `Resumed` each time the login screen comes back to the foreground. That is the only
  automatic trigger for a poll (nextcloud-auth "Wait for return to the app").
- Login pages from the controller's `browserRequests` are opened with `ACTION_VIEW`, so the user's default browser and
  its existing Nextcloud session are used. Without a browser the request is dropped, and "Open the browser again" can
  retry it.
- When the login succeeds, `AppContainer.loggedIn()` stores the credentials and starts the first sync; the navigation
  then shows the entry list.

### Entry view

- Content blocks from `:domain` are rendered natively, not in a WebView: paragraphs and headings as text, list items
  with bullet or number and indentation by depth, quotes with a bar, rules as dividers, attachments as buttons.
- `RichText` becomes an `AnnotatedString`. Bold, italic and code become span styles, and links become
  `LinkAnnotation.Url`, which opens the browser through `LocalUriHandler`.
- The date is shown with `FormatStyle.MEDIUM` date and `FormatStyle.SHORT` time in the device's locale and time zone.
  The author line is left out when there is no author.
- Images are loaded by Coil (`SubcomposeAsyncImage`), fitted to the width with their aspect ratio and rounded. A
  200 dp placeholder with an image icon is shown while loading, and "The image could not be loaded" if loading fails.
- The space between blocks comes from `blockGap(previous, block)`: 16 dp between blocks, 4 dp between items of one
  list, 24 dp around a rule, 8 dp extra above a heading.
- The image loader (`EntryImages.newImageLoader`) has no disk cache and uses the HTTPS-only client. Its memory cache is
  cleared when the entry view is left, so reopening an entry loads its images from the network again. `http://` image
  URLs were already rewritten to `https://` by the parser in `:domain`.

### Deep link

`EntryIntents.open(context, itemId)` builds the intent a widget row sends: `MainActivity` with the data URI
`nextrss://entry/<id>`. Putting the id in the URI makes each row's pending intent distinct. `MainActivity` reads it in
`onCreate` (not after a configuration change, when the entry is already open) and in `onNewIntent`. The navigation
then opens the entry on top of the entry list. Other intents carry no entry (`EntryIntents.itemId` returns `null`).

### Licenses

The GPLv3 text is the repository's `LICENSE`, copied into the app's assets at build time by the Gradle task
`licenseAsset` (`app/build.gradle.kts`). The third-party list is maintained by hand in `Licenses.THIRD_PARTY`; it must
be updated when a distributed dependency is added.

## Widget

A Glance app widget (`NextRssWidget`, receiver `NextRssWidgetReceiver`).

- `provideGlance` collects `container.widgetState`, so the widget shows the same entries and sync status as the entry
  list. The layout per [widget state](architecture.md#widget) is the composable `WidgetContent`.
- Header: the app name (tap opens the app), a sync-problem icon after a failed refresh, and either a progress indicator
  while a sync is `Running` or the refresh button. The button's `RefreshAction` requests the unique sync.
- Rows show title (or "(untitled)") and feed. A tap opens `EntryIntents.open(context, itemId)`.
- Without an account, the whole area below the header says so and opens the app, which shows the login.
- Redraws: `WidgetUpdates.run` in `NextRssApplication` calls `updateAll()` whenever `widgetState` changes, for example
  after a sync, after an entry was read, or after logout. There is no update period (`updatePeriodMillis="0"`).
- Size (`res/xml/widget_info.xml`): minimum 180 × 110 dp, resizable down to 110 × 110 dp, 3 × 3 cells by default.
  The picker preview is `res/layout/widget_preview.xml`.

## Look

The visual design is the [design handoff](../openspec/changes/add-mvp-reader/handoff/README.md) on the
[Cloudsync](https://claude.ai/artifact/X3aFsDXLL1qTFopup2nsA4) design system, which NextRss shares with NextAlarm and
NextGallery. Where this section and the handoff disagree, the code was changed on purpose and this section is right.

| Part | Where | What |
| --- | --- | --- |
| Theme | `ui/theme/Theme.kt` | `NextRssTheme` follows the system's light or dark mode with the fixed `LightColors`/`DarkColors`; the wallpaper's colours are not used. `NextRssTypography` (Roboto), `NextRssShapes` (4/8/12/28 dp). |
| Sync colours | `SyncColors`, `LocalSyncColors` | Cloudsync's `sync-*` tokens, which Material 3 has no roles for. `errorIcon` is the icon on the error banner. |
| Reading styles | `ReaderTypography` | Body 17/28 sp, headings 1 to 6, inline code, for the entry body only. |
| Margins | `ScreenPadding`, `ReadingPadding` | 16 dp on lists, settings and login; 24 dp on the entry view. |
| Shared components | `ui/theme/Components.kt` | Top bar (switches to `surfaceContainer` when content scrolls under it), banner, progress row, settings section label, row and dividers. |
| Icons | `res/drawable/ic_*.xml` | Material Symbols Rounded, white, tinted where they are shown. |
| Launcher icon | `res/mipmap-anydpi/ic_launcher.xml` | Background, foreground and monochrome layers in `res/drawable/ic_launcher_*.xml`. |
| Widget | `NextRssWidget.kt`, `res/layout/widget_preview.xml` | `GlanceTheme` with the same colour schemes; rows in `surfaceContainer`. The picker preview takes its colours from `res/values(-night)/colors.xml`. |

Banners show sync and login problems:

| Situation | Style |
| --- | --- |
| The server could not be reached | offline: grey, `cloud_off` icon |
| The server answered with an error, or no longer accepts the login | error: `errorContainer`, `sync_problem` icon |
| The login is not finished yet | info: `surfaceContainer`, `info` icon |

Inline code is drawn with a background span, so it has no rounded corners or side padding, unlike the handoff's
mock-up; Compose text has no rounded span backgrounds.

## Tests

| Layer | Where | What |
| --- | --- | --- |
| Robolectric | `app/src/test`, `data/src/test` | container, workers, sync controller, every screen state, ViewModels, navigation, widget content and actions, Room store, credential store |
| Instrumented (API 37 emulator) | `data/src/androidTest`, `app/src/androidTest` | Keystore cipher, the widget's deep link with the real database and Keystore |
| On device (Pixel 10a) | manual | browser login handoff, widget on the launcher, end-to-end sync (tasks.md 11.3–11.5) |
