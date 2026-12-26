# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: Read-marks delivered first`
- TO: `### Requirement: State changes delivered first`
- FROM: `### Requirement: Read-mark queue`
- TO: `### Requirement: State change queue`
- FROM: `### Requirement: Read-mark delivery on open`
- TO: `### Requirement: Prompt state change delivery`
- FROM: `### Requirement: Unread entry sync`
- TO: `### Requirement: Entry sync`
- FROM: `### Requirement: Feed metadata sync`
- TO: `### Requirement: Feed and folder sync`

## MODIFIED Requirements

### Requirement: State changes delivered first
Each sync SHALL first deliver all queued state changes (read, unread, star, unstar) to the server, then download folders, feeds and entries, so that changes made on the device are not undone by the download.

#### Scenario: Entry read offline
- **WHEN** the user opened an entry while offline and later triggers a sync with connectivity
- **THEN** the server marks that entry read and it does not reappear in the unread list

#### Scenario: Entry starred offline
- **WHEN** the user starred an entry while offline and later triggers a sync with connectivity
- **THEN** the server stars that entry and it stays in the Starred list

### Requirement: State change queue
Reading, marking unread, starring or unstarring an entry on the device SHALL take effect locally immediately and SHALL be recorded in a persistent queue until the server confirms it. For each entry, the queue SHALL keep only the latest read state and the latest starred state, and deliver them as they are. Queued changes MUST survive app restarts and failed syncs.

#### Scenario: Server unreachable during sync
- **WHEN** a sync fails to deliver queued changes because the server is unreachable
- **THEN** the changes stay queued and the entries keep their local state

#### Scenario: App restarted with queued marks
- **WHEN** the app is restarted while read, unread, star or unstar marks are queued
- **THEN** the queued marks are still delivered on the next sync

#### Scenario: Read, then marked unread before delivery
- **WHEN** the user opens an entry and marks it unread before the read-mark was delivered
- **THEN** the server ends up with the entry unread

#### Scenario: Read and starred
- **WHEN** the user opens an unread entry and stars it before anything was delivered
- **THEN** the server ends up with the entry read and starred

#### Scenario: Change made while a delivery is under way
- **WHEN** a read-mark is being sent and the user marks the same entry unread before the server answers
- **THEN** the unread mark stays queued and is delivered after the read-mark, so the server ends up with the entry unread

#### Scenario: Change made while a sync is under way
- **WHEN** the user opens an unread entry while a sync is downloading entries
- **THEN** the entry stays read on the device after the sync, and the server marks it read shortly after the sync

### Requirement: Prompt state change delivery
When an entry's read or starred state changes on the device and the device is online, the app SHALL attempt to deliver the change to the server promptly, without waiting for the next user-triggered sync.

#### Scenario: Entry opened while online
- **WHEN** the user opens an unread entry while the server is reachable
- **THEN** the entry is marked read on the server shortly afterwards, without a manual sync

#### Scenario: Entry starred while online
- **WHEN** the user stars an entry while the server is reachable
- **THEN** the entry is starred on the server shortly afterwards, without a manual sync

### Requirement: Entry sync
Each sync SHALL make the local entries match the server for every unread entry, the 200 newest entries of all feeds read or not, and every starred entry, including their read and starred state. Local entries outside these SHALL be removed. An entry with a queued state change SHALL keep its local value for that state until the change is delivered.

#### Scenario: New entry on server
- **WHEN** Nextcloud fetched a new item for a subscribed feed and the user syncs
- **THEN** the entry appears in the Unread list and in the widgets that show its feed

#### Scenario: Entry read on another device
- **WHEN** the user read an entry on another device and then syncs on the phone
- **THEN** that entry leaves the Unread lists, and it is in the Read list if it is among the 200 newest entries

#### Scenario: Entry starred on another device
- **WHEN** the user starred an entry on another device and then syncs on the phone
- **THEN** that entry is in the Starred list

#### Scenario: Old read entry
- **WHEN** a read, unstarred entry is no longer among the 200 newest entries and the user syncs
- **THEN** the entry is removed from the device

#### Scenario: Old starred entry
- **WHEN** a starred, read entry is older than the 200 newest entries
- **THEN** the entry stays on the device and in the Starred list

### Requirement: Feed and folder sync
Each sync SHALL download the folders and the subscribed feeds with their titles and folder, so that each entry can show its feed source and the lists can be grouped by folder. Folders and feeds removed in Nextcloud SHALL be removed locally, feeds together with their entries.

#### Scenario: Feed renamed in Nextcloud
- **WHEN** a feed's title was changed in Nextcloud and the user syncs
- **THEN** entries of that feed show the new title as their source

#### Scenario: Feed unsubscribed in Nextcloud
- **WHEN** a feed was removed in Nextcloud and the user syncs
- **THEN** the feed and its entries no longer appear in the app or widgets

#### Scenario: Feed moved to another folder
- **WHEN** a feed was moved from the folder "News" to "Comics" in Nextcloud and the user syncs
- **THEN** the drawer lists the feed under "Comics" and the folder lists follow

#### Scenario: Folder renamed in Nextcloud
- **WHEN** a folder was renamed in Nextcloud and the user syncs
- **THEN** the drawer and the widgets show the new name
