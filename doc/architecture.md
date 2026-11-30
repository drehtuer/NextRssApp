# Architecture

NextRss shows the unread entries of a [Nextcloud News](https://github.com/nextcloud/news) account in an app and a
home-screen widget, and sends read-marks back to the server. This document describes how the app is built, the state
machines that drive it and the transitions between its screens. The adapters have their own documents:

- [Nextcloud adapter](nextcloud.md): login and sync over HTTPS.
- [Android adapter](android.md): wiring, background work, screens, widget and credential storage.
- [Database](database.md): the Room schema and its transactions.

The planning artifacts (proposal, specs, design, tasks) are in [`openspec/`](../openspec/). Where this document and
the code disagree, the code is right and this document has to be fixed.

## Modules

```text
  :app        Android application: Compose screens, ViewModels, Glance widget, WorkManager workers, AppContainer
   |   \
   |    \--> :nextcloud   Kotlin/JVM: Retrofit/OkHttp client for News API v1-3 and Login Flow v2
   v           |
  :data        |          Android library: Room stores, DataStore credential store, Keystore cipher
   |           |
   v           v
  :domain                 Kotlin/JVM: all decisions (state machines, sync, parsing) and the interfaces the others implement
```

| Module | Kind | Contains | Depends on |
| --- | --- | --- | --- |
| `:domain` | Kotlin/JVM | Login state machine, account state, sync engine and reconciliation, mark-read, open-entry and logout use cases, HTML → content blocks, entry list and widget state, interfaces (`EntryStore`, `PendingOpStore`, `CredentialStore`, `SecretCipher`, `NewsService`, `LoginFlowService`, `ReadMarkDelivery`, `LocalData`) | Jsoup, kotlinx.coroutines |
| `:nextcloud` | Kotlin/JVM | `NewsService` and `LoginFlowService` over HTTPS, error mapping | `:domain`, OkHttp, Retrofit, kotlinx.serialization |
| `:data` | Android library | `RoomLocalStore` (`EntryStore`, `PendingOpStore`, `LocalData`), `DataStoreCredentialStore`, `KeystoreSecretCipher` | `:domain`, Room, DataStore |
| `:app` | Android application | `AppContainer`, `NextRssApplication`, workers, `SyncController`, screens and ViewModels, widget | all of the above, Compose, WorkManager, Glance, Coil |

Rules (see also [`.claude/CLAUDE.md`](../.claude/CLAUDE.md)):

- `:domain` and `:nextcloud` never depend on Android, so all behaviour is testable on the JVM.
- Every decision is made in `:domain`. ViewModels, workers, DAOs, the widget and the Keystore cipher only translate
  between Android APIs and `:domain`.
- Objects are wired by hand in `AppContainer`; there is no DI framework.

## State machines

The app's behaviour is driven by six state machines. Each one has a defined state for every input; inputs a state does
not handle are ignored and leave the state unchanged.

| State machine | Defined in | States |
| --- | --- | --- |
| [Account](#account) | `:domain` `Account` | `Loading`, `LoggedOut`, `LoggedIn`, `NeedsReconnect` |
| [Login](#login) | `:domain` `LoginStateMachine` | `EnteringUrl`, `Initiating`, `WaitingForBrowser`, `Polling`, `Expired`, `LoggedIn` |
| [Sync status](#sync-status) | `:domain` `SyncStatus`, mapped in `:app` `SyncController` | `Idle`, `Running`, `Failed(error)` |
| [Entry view](#entry-view) | `:app` `EntryViewModel` | `Loading`, `Shown`, `Missing` |
| [Logout dialog](#logout-dialog) | `:app` `SettingsViewModel` | none, `Confirm`, `Working`, `Offline` |
| [Widget](#widget) | `:domain` `widgetState()` | `Loading`, `LoggedOut`, `Entries` |

### Account

Whether the app has a Nextcloud account, and whether the server still accepts it. Every screen and the widget follow
it; the [navigation](#screens-and-transitions) changes screens when it changes.

```mermaid
stateDiagram-v2
    [*] --> Loading
    Loading --> LoggedIn: load(), credentials stored
    Loading --> LoggedOut: load(), nothing stored
    LoggedOut --> LoggedIn: loggedIn(credentials)
    LoggedIn --> NeedsReconnect: authenticationFailed()
    NeedsReconnect --> LoggedIn: loggedIn(credentials)
    LoggedIn --> LoggedOut: loggedOut()
    NeedsReconnect --> LoggedOut: loggedOut()
```

| State \ input | `load()` | `loggedIn(c)` | `authenticationFailed()` | `loggedOut()` |
| --- | --- | --- | --- | --- |
| `Loading` | `LoggedIn` or `LoggedOut` | `LoggedIn` | ignored | `LoggedOut` |
| `LoggedOut` | `LoggedIn` or `LoggedOut` | `LoggedIn` | ignored | `LoggedOut` |
| `LoggedIn` | `LoggedIn` or `LoggedOut` | `LoggedIn` (new credentials) | `NeedsReconnect` | `LoggedOut` |
| `NeedsReconnect` | `LoggedIn` or `LoggedOut` | `LoggedIn` | ignored | `LoggedOut` |

- `load()` runs once when the process starts (`NextRssApplication.onCreate`) and reads the
  [credential store](android.md#credential-storage). Workers wait for it to leave `Loading` before they send a request.
- `authenticationFailed()` is called by the sync engine when the server answers `401`.
- `NeedsReconnect` is kept in memory only: after a restart the account is `LoggedIn` again until the next `401`.
- `loggedOut()` is called by the logout use case after the local data and the credentials are deleted.

### Login

The Nextcloud Login Flow v2 as a pure state machine (`LoginStateMachine.transition(state, event)`), run by
`LoginController`, which carries out the effects with the [Nextcloud adapter](nextcloud.md#login). The protocol is
described there; this is the app's side of it.

```mermaid
stateDiagram-v2
    [*] --> EnteringUrl
    EnteringUrl --> EnteringUrl: UrlChanged, or Submit with an invalid URL
    EnteringUrl --> Initiating: Submit with a valid URL / Initiate
    Initiating --> WaitingForBrowser: InitiateSucceeded / OpenBrowser
    Initiating --> EnteringUrl: InitiateFailed
    WaitingForBrowser --> Polling: Resumed or CheckAgain / Poll
    WaitingForBrowser --> WaitingForBrowser: ReopenBrowser / OpenBrowser
    WaitingForBrowser --> Expired: Resumed, CheckAgain or ReopenBrowser after 20 minutes
    WaitingForBrowser --> EnteringUrl: StartOver
    Polling --> LoggedIn: PollFinished Granted / StoreCredentials
    Polling --> WaitingForBrowser: PollFinished NotYet or Failed
    Polling --> Expired: PollFinished NotYet after 20 minutes
    Expired --> EnteringUrl: StartOver
    LoggedIn --> [*]
```

Every (state, event) pair, as `LoginStateMachineTest` checks them. "—" means the event is ignored: the state and the
screen stay as they are and no effect runs.

| State \ event | `UrlChanged` | `Submit` | `InitiateSucceeded` | `InitiateFailed` | `Resumed` | `CheckAgain` | `ReopenBrowser` | `PollFinished` | `StartOver` |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `EnteringUrl` | `EnteringUrl(text)`, error cleared | valid: `Initiating` + Initiate; invalid: `EnteringUrl` + URL error | — | — | — | — | — | — | — |
| `Initiating` | — | — | `WaitingForBrowser` + OpenBrowser | `EnteringUrl(server)` + NotNextcloud or Unreachable error | — | — | — | — | — |
| `WaitingForBrowser` | — | — | — | — | `Polling` + Poll, or `Expired` | `Polling` + Poll, or `Expired` | same state + OpenBrowser, or `Expired` | — | `EnteringUrl(server)` |
| `Polling` | — | — | — | — | — | — | — | Granted: `LoggedIn` + StoreCredentials; NotYet: `WaitingForBrowser(notFinished)` or `Expired`; Failed: `WaitingForBrowser(notFinished, error)` | — |
| `Expired` | — | — | — | — | — | — | — | — | `EnteringUrl(server)` |
| `LoggedIn` | — | — | — | — | — | — | — | — | — |

Why no state can get stuck:

- `Initiating` and `Polling` ignore every user event, but each has exactly one request in flight, and
  `LoginController` turns every outcome of that request into `InitiateSucceeded`/`InitiateFailed` or `PollFinished`.
  The HTTP client's timeouts (15 s connect, 30 s read) bound how long that takes.
- `WaitingForBrowser` and `Expired` offer `StartOver`; `WaitingForBrowser` also offers `CheckAgain` and
  `ReopenBrowser`.
- `LoggedIn` is final. `StoreCredentials` makes the account `LoggedIn`, and the navigation then leaves the login.
- A Login Flow v2 token lives for 20 minutes (`FLOW_LIFETIME`); after that every check or reopen leads to `Expired`
  instead of a request that cannot succeed.
- No request is sent while the browser is in front: polling happens only on `Resumed` (the login screen came back to
  the foreground) or `CheckAgain`.

Process death: `LoginStateSaver` keeps the state in the ViewModel's `SavedStateHandle`. It saves the state
`LoginState.restored()` returns, which falls back to the step before a request that was in flight:

| Saved state | Restored as |
| --- | --- |
| `EnteringUrl(input, error)` | `EnteringUrl(input)` (error dropped) |
| `Initiating(server)` | `EnteringUrl(server)` |
| `WaitingForBrowser(...)` | `WaitingForBrowser(...)` without error |
| `Polling(...)` | `WaitingForBrowser(...)` |
| `Expired(server)` | `Expired(server)` |
| `LoggedIn` | not saved; the account holds the credentials |

### Sync status

The status of the latest sync. `SyncController` derives it from the `WorkInfo` of the unique work `"sync"`, so the
entry list and the widget show the same sync wherever it was started.

| `WorkInfo` of `"sync"` | `SyncStatus` |
| --- | --- |
| none (never synced, or pruned) | `Idle` |
| `ENQUEUED`, `BLOCKED`, `RUNNING` | `Running` |
| `SUCCEEDED`, `CANCELLED` | `Idle` |
| `FAILED` | `Failed(error)`, the error from the worker's output data |

What the user is told (`syncProblem()` in `:domain`):

| Account | Sync status | Problem |
| --- | --- | --- |
| `NeedsReconnect` | any | `RECONNECT` |
| `LoggedIn` | `Failed(Connectivity)` | `UNREACHABLE` |
| `LoggedIn` | `Failed(Authentication)` | `RECONNECT` |
| `LoggedIn` | `Failed(Server)` | `SERVER_ERROR` |
| `LoggedIn` | `Idle`, `Running` | none |
| `Loading`, `LoggedOut` | any | none |

A failure stays visible until the next sync succeeds. Logout cancels and prunes all work, so a new account starts at
`Idle`.

### Entry view

`EntryViewModel` opens the entry once with the `OpenEntry` use case, which loads it, turns its body into content blocks
and marks it read.

```mermaid
stateDiagram-v2
    [*] --> Loading
    Loading --> Shown: entry stored, marked read
    Loading --> Missing: entry not stored
```

`Shown` keeps the loaded entry, so the entry stays readable although marking it read removed it from the database.
`Missing` makes the screen return to the entry list with the message "This entry is no longer available".

### Logout dialog

`SettingsViewModel` runs the `Logout` use case of `:domain`. The use case decides whether the user has to confirm a
local-only logout; the ViewModel only shows the matching dialog.

```mermaid
stateDiagram-v2
    [*] --> None
    None --> Confirm: logout selected
    Confirm --> None: cancel
    Confirm --> Working: confirm
    Working --> None: LoggedOut
    Working --> Offline: NeedsConfirmation
    Offline --> None: cancel
    Offline --> Working: log out anyway
```

`Working` cannot be dismissed; it ends when the use case returns. After `LoggedOut` the account is `LoggedOut` and the
navigation shows the login.

### Widget

`widgetState()` in `:domain` derives the widget's state from the account, the unread entries and the sync status.

| Account | Widget state | Shown |
| --- | --- | --- |
| `Loading` | `Loading` | header only |
| `LoggedOut` | `LoggedOut` | "No Nextcloud account is connected. Tap to log in." |
| `LoggedIn`, `NeedsReconnect` | `Entries(entries, refreshing, failed)` | up to 50 entries, or "Nothing unread"; refresh button, progress while `Running`, error icon while a problem is reported |

## Screens and transitions

The app has one activity, `MainActivity`, with a Navigation Compose graph (`NextRssNavigation`). The browser is outside
the app; the widget lives on the home screen.

```mermaid
stateDiagram-v2
    [*] --> Blank: app started
    Blank --> Login: account LoggedOut
    Blank --> EntryList: account LoggedIn or NeedsReconnect
    Login --> Browser: Connect, Open the browser again
    Browser --> Login: user returns to the app
    Login --> EntryList: login completed
    EntryList --> EntryView: row tapped
    EntryView --> EntryList: back, or entry missing
    EntryList --> Settings: settings action
    Settings --> EntryList: back
    Settings --> Licenses: Licenses
    Licenses --> Settings: back
    Settings --> Login: logout completed
    EntryList --> Login: Reconnect
    Login --> EntryList: back after Reconnect
    Widget --> EntryView: entry row tapped, logged in
    Widget --> Login: tapped while logged out
    Widget --> EntryList: header tapped, logged in
```

`Blank` is the moment it takes to read the stored account: the activity draws nothing until the account is no longer
`Loading`. The start destination is chosen once, from the first loaded account state.

### Transition table

Every input each screen accepts and where it leads. "Stack" is the back stack afterwards, bottom first.

| From | Input | To | Stack | Notes |
| --- | --- | --- | --- | --- |
| (start) | account `LoggedOut` | Login | Login | |
| (start) | account `LoggedIn` or `NeedsReconnect` | Entry list | EntryList | |
| Login | Connect, valid URL | Login (`Initiating`) → browser | unchanged | see [login](#login) |
| Login | any login event | Login in the new state | unchanged | never leaves the screen by itself |
| Login | account becomes `LoggedIn` | Entry list | EntryList | whole stack replaced |
| Login | back | previous screen, or app closed | | Entry list when it was opened by Reconnect |
| Entry list | row tapped | Entry view | EntryList, EntryView | |
| Entry list | pull down | Entry list, refreshing | unchanged | starts the unique sync |
| Entry list | settings action | Settings | EntryList, Settings | |
| Entry list | Reconnect | Login, server prefilled | EntryList, Login | only shown with problem `RECONNECT` |
| Entry list | back | app closed | | |
| Entry view | back (top bar or system) | Entry list | EntryList | the entry is gone from the list, it was marked read |
| Entry view | state `Missing` | Entry list with message | EntryList | |
| Entry view | link or attachment tapped | browser | unchanged | the app stays on the entry view |
| Settings | back | Entry list | EntryList | |
| Settings | Licenses | Licenses | EntryList, Settings, Licenses | |
| Settings | repository link | browser | unchanged | |
| Settings | logout completed (account `LoggedOut`) | Login | Login | whole stack replaced |
| Licenses | back | Settings | EntryList, Settings | |
| Licenses | third-party license tapped | browser | unchanged | |
| any but Login | account becomes `LoggedOut` | Login | Login | whole stack replaced |
| any | account becomes `NeedsReconnect` | unchanged | unchanged | the entry list shows the reconnect prompt |
| any, logged in | widget entry row (`nextrss://entry/<id>`) | Entry view | EntryList, EntryView | everything above the entry list is removed first |
| Login, logged out | widget entry row | Login | unchanged | the request is dropped |
| any | widget header or logged-out message | app in its current state | unchanged | `MainActivity` is `singleTask` |

### Completeness check

The transitions were checked against `NextRssNavigation` for screens and states without a way out or without a
defined target:

- **Every screen has a way back.** Entry view, Settings and Licenses go back to the screen below them. The entry list
  and the login at the bottom of the stack close the app, as Android expects. No screen can be reached without the
  entry list or the login below it.
- **Every account change has a target.** `LoggedOut` always leads to the login, `LoggedIn` leads from the login to the
  entry list, and `NeedsReconnect` keeps the screen. The account cannot be `LoggedOut` on a screen that needs an
  account, because the stack is replaced in the same step.
- **The entry list is below every entry view.** An entry view is only opened from the entry list or by a widget row
  while logged in, which removes everything above the entry list first. The entry list is the start destination of
  every logged-in session, and a completed login replaces the stack with it.
- **A missing entry has a target.** The entry view returns to the entry list and tells the user.
- **Every state of every state machine has a screen.** Login states are shown by the login screen, the entry view's
  `Loading` and `Missing` show progress until they are handled, `Working` shows progress until logout returns, and the
  widget has a layout for each of its states.

Edge cases found while checking, with their current behaviour:

| Case | Behaviour | Defined? |
| --- | --- | --- |
| Process killed while an entry is open, then restored | The entry was deleted when it was marked read, so the restored entry view is `Missing`: the app shows the entry list and "This entry is no longer available". | Defined, but the message is misleading. |
| Reading the stored account fails (I/O error in DataStore) | The exception is not caught; the app crashes instead of staying blank. | Defined (crash), not handled. |
| Logout while the account is `NeedsReconnect` and read-marks are queued | Delivering them fails with `401`, so the offline dialog appears and says the server cannot be reached, although it rejected the login. | Defined, wrong wording. |
| Reconnect with a different Nextcloud account | Read-marks queued for the old account are sent to the new one by item id; the next sync replaces the old account's feeds and entries. | Defined, but can mark wrong items read on the new account. |
| Widget entry row tapped while logged out | The login is shown, and the entry is not opened after the login. | Defined. |

## Data flows

**Sync** (unique work `"sync"`, policy `KEEP`; started by pull-to-refresh, the widget's refresh button and once after
login):

```text
SyncWorker -> AppContainer.sync()          waits until the account is loaded
  -> SyncEngine.sync()
       1. deliver queued read-marks        failure: stop, keep everything
       2. GET feeds                        failure: stop
       3. GET unread items                 failure: stop
       4. reconcile(...) -> SyncPlan       pure function in :domain
       5. EntryStore.apply(plan)           one Room transaction
  -> Success, or Failure(error) in the work's output data
  401 at any step -> Account.authenticationFailed()
```

**Opening an entry:**

```text
EntryViewModel -> OpenEntry(itemId)
  -> EntryStore.entry(itemId)              null: Missing
  -> EntryContent.blocks(body, url, enclosure)
  -> MarkRead(itemId)                      one transaction: delete the item, queue a READ op
       -> SyncController.requestReadMarkPush()   unique work "push-reads", needs a network
```

**What the widget and the list show:** `AppContainer.entryListState` and `AppContainer.widgetState` combine the account
state, the unread entries (a Room `Flow`) and the sync status. Both screens observe the same flows; the widget is
redrawn whenever its state changes.

The protocol details are in [Nextcloud adapter](nextcloud.md), the Android side in [Android adapter](android.md), and
the tables in [Database](database.md).
