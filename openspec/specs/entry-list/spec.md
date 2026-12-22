# entry-list Specification

## Purpose

Shows the user's unread entries from all subscribed feeds inside the app, as the app's main screen and entry point into reading.

## Requirements

### Requirement: Unread entries only
The entry list SHALL show only unread entries. An entry marked read on the device or on the server SHALL disappear from the list.

#### Scenario: Returning from a read entry
- **WHEN** the user opens an entry from the list and navigates back
- **THEN** that entry is no longer shown in the list

### Requirement: Mixed list ordered by publish date
The entry list SHALL show entries of all feeds in a single list, ordered by publish date with the newest entry first. Entries with the same publish date SHALL keep a stable order across refreshes.

#### Scenario: Entries from several feeds
- **WHEN** feed A has an entry published at 10:00 and feed B has entries published at 09:00 and 11:00
- **THEN** the list shows B 11:00, A 10:00, B 09:00 in that order

### Requirement: Row content
Each row SHALL show the entry title and the title of the feed it belongs to. Entry titles containing HTML entities or markup SHALL be shown as plain text.

#### Scenario: Row shows title and source
- **WHEN** an entry titled "Episode 42" from the feed "Example Comic" is listed
- **THEN** its row shows "Episode 42" and "Example Comic"

#### Scenario: Entry without title
- **WHEN** an entry has an empty title
- **THEN** its row shows a placeholder instead of an empty line

### Requirement: Open entry from list
Tapping a row SHALL open that entry in the entry view.

#### Scenario: Tap opens entry
- **WHEN** the user taps a row
- **THEN** the entry view for that entry is shown

### Requirement: Pull-to-refresh
The entry list SHALL support pull-to-refresh, which triggers a sync as defined by feed-sync, and SHALL show the updated list when the sync finishes.

#### Scenario: New entries after refresh
- **WHEN** the user pulls to refresh and the server has new unread entries
- **THEN** the new entries appear in the list in publish-date order

### Requirement: Offline availability of the list
The entry list SHALL be shown from local data without requiring a network connection.

#### Scenario: Opening the app offline
- **WHEN** the user opens the app without connectivity after an earlier successful sync
- **THEN** the list shows the unread entries from the last sync

### Requirement: Empty state
When there are no unread entries, the entry list SHALL show an empty state that tells the user there is nothing unread and that pulling down refreshes.

#### Scenario: Everything read
- **WHEN** all entries are read
- **THEN** the list shows the empty state instead of rows
