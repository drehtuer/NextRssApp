# feed-sync Specification

## Purpose

Keeps the device's local copy of feeds and unread entries consistent with the user's Nextcloud News instance, and delivers read state changed on the device back to the server.

## Requirements

### Requirement: Manual sync trigger
The app SHALL synchronize with Nextcloud News only when the user requests it, via pull-to-refresh in the entry list or the refresh button in the widget, plus once immediately after a successful login. The app MUST NOT run scheduled or periodic sync.

#### Scenario: Pull-to-refresh starts sync
- **WHEN** the user pulls to refresh in the entry list
- **THEN** a sync runs and the list shows a progress indicator until it finishes

#### Scenario: No background sync
- **WHEN** the app is not used and no refresh is requested
- **THEN** no sync requests are sent to the server

#### Scenario: Initial sync after login
- **WHEN** login completes successfully
- **THEN** a sync runs without further user action

### Requirement: Single sync at a time
When a sync is requested while another sync is running, the app SHALL NOT start a second concurrent sync; the running sync SHALL serve both requests.

#### Scenario: Refresh pressed twice
- **WHEN** the user presses the widget refresh button while a sync started from the app is running
- **THEN** only one sync runs and both the app and the widget update when it finishes

### Requirement: Read-marks delivered first
Each sync SHALL first deliver all queued read-marks to the server, then download feeds and entries, so that entries read on the device do not reappear as unread.

#### Scenario: Entry read offline
- **WHEN** the user opened an entry while offline and later triggers a sync with connectivity
- **THEN** the server marks that entry read and it does not reappear in the unread list

### Requirement: Feed metadata sync
Each sync SHALL download the list of subscribed feeds with their titles, so that each entry can show its feed source. Feeds removed in Nextcloud SHALL be removed locally together with their entries.

#### Scenario: Feed renamed in Nextcloud
- **WHEN** a feed's title was changed in Nextcloud and the user syncs
- **THEN** entries of that feed show the new title as their source

#### Scenario: Feed unsubscribed in Nextcloud
- **WHEN** a feed was removed in Nextcloud and the user syncs
- **THEN** the feed and its entries no longer appear in the app or widget

### Requirement: Unread entry sync
Each sync SHALL make the local set of unread entries match the server: entries unread on the server are added or updated locally, and local entries that are read on the server or no longer exist there are removed from the unread set.

#### Scenario: New entry on server
- **WHEN** Nextcloud fetched a new item for a subscribed feed and the user syncs
- **THEN** the entry appears in the entry list and the widget

#### Scenario: Entry read on another device
- **WHEN** the user read an entry on another device and then syncs on the phone
- **THEN** that entry disappears from the entry list and the widget

### Requirement: Read-mark queue
Marking an entry read on the device SHALL take effect locally immediately and SHALL be recorded in a persistent queue until the server confirms it. Queued read-marks MUST survive app restarts and failed syncs.

#### Scenario: Server unreachable during sync
- **WHEN** a sync fails to deliver queued read-marks because the server is unreachable
- **THEN** the read-marks stay queued and the entries stay hidden from the unread lists

#### Scenario: App restarted with queued marks
- **WHEN** the app is restarted while read-marks are queued
- **THEN** the queued read-marks are still delivered on the next sync

### Requirement: Read-mark delivery on open
When an entry is marked read and the device is online, the app SHALL attempt to deliver the read-mark to the server promptly, without waiting for the next user-triggered sync.

#### Scenario: Entry opened while online
- **WHEN** the user opens an unread entry while the server is reachable
- **THEN** the entry is marked read on the server shortly afterwards, without a manual sync

### Requirement: Sync failure feedback
When a sync fails, the app SHALL keep the existing local entries, SHALL tell the user that the sync failed, and SHALL distinguish authentication failures from connectivity failures.

#### Scenario: No network
- **WHEN** the user pulls to refresh without connectivity
- **THEN** the list keeps its current entries and a message says the server could not be reached

#### Scenario: Authentication failure
- **WHEN** the server rejects the credentials during sync
- **THEN** the user is offered to reconnect the account, as defined by nextcloud-auth
