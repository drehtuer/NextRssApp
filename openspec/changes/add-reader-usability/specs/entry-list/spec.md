# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: Unread entries only`
- TO: `### Requirement: Entries of the chosen list`

## MODIFIED Requirements

### Requirement: Entries of the chosen list
The entry list SHALL show the entries that match the chosen state filter and source, as defined by entry-filters. With the Unread filter, an entry marked read on the device or on the server SHALL disappear from the list.

#### Scenario: Returning from a read entry
- **WHEN** the Unread filter is chosen and the user opens an entry from the list and navigates back
- **THEN** that entry is no longer shown in the list

#### Scenario: Returning from an entry marked unread
- **WHEN** the Read filter is chosen and the user opens a read entry, marks it unread and navigates back
- **THEN** that entry is no longer shown in the list

### Requirement: Mixed list ordered by publish date
The entry list SHALL show the entries of all feeds of its source in a single list, ordered as defined by entry-filters: by publish date with the newest entry first. Entries with the same publish date SHALL keep a stable order across refreshes.

#### Scenario: Entries from several feeds
- **WHEN** feed A has an entry published at 10:00 and feed B has entries published at 09:00 and 11:00
- **THEN** the list shows B 11:00, A 10:00, B 09:00 in that order

### Requirement: Offline availability of the list
The entry list SHALL be shown from local data without requiring a network connection, for every state filter and source.

#### Scenario: Opening the app offline
- **WHEN** the user opens the app without connectivity after an earlier successful sync
- **THEN** the list shows the entries of the chosen list from the last sync

#### Scenario: Switching filter offline
- **WHEN** the user switches to the Starred filter without connectivity
- **THEN** the list shows the starred entries from the last sync

### Requirement: Empty state
When the chosen list has no entries, the entry list SHALL show an empty state that names what is missing (nothing unread, nothing read, nothing starred) and that pulling down refreshes.

#### Scenario: Everything read
- **WHEN** the Unread filter is chosen and all entries of the source are read
- **THEN** the list shows the "nothing unread" empty state instead of rows

#### Scenario: Nothing starred
- **WHEN** the Starred filter is chosen and no entry of the source is starred
- **THEN** the list shows the "nothing starred" empty state instead of rows

## ADDED Requirements

### Requirement: Choosing the source
The entry list SHALL offer a drawer that lists "All feeds", then the folders with their feeds below them, then the feeds without a folder, each with its unread count. Choosing an item SHALL show that source and close the drawer.

#### Scenario: Open a folder
- **WHEN** the user opens the drawer and chooses the folder "Comics"
- **THEN** the drawer closes and the list shows the entries of the feeds in "Comics" that match the state filter

#### Scenario: Counts in the drawer
- **WHEN** the feed A has 4 unread entries
- **THEN** the drawer shows 4 next to A

### Requirement: Choosing the state filter
The entry list SHALL offer a control to switch between the Unread, Read and Starred filters without leaving the list. The control SHALL show which filter is active.

#### Scenario: Switch to starred
- **WHEN** the user chooses Starred in the filter control
- **THEN** the list shows the starred entries of the current source and the control marks Starred as active

### Requirement: List title
The entry list's top bar SHALL show the name of the current source: "All feeds", the folder name or the feed title.

#### Scenario: Title of a feed list
- **WHEN** the source is the feed "Example Comic"
- **THEN** the top bar shows "Example Comic"

### Requirement: Remembered list
The app SHALL remember the chosen state filter and source, and show them again after the app is closed and opened.

#### Scenario: Reopening the app
- **WHEN** the user chose the Starred filter for the folder "Comics" and restarts the app
- **THEN** the list shows the starred entries of "Comics"

### Requirement: Read and starred rows
A row SHALL show a star marker when its entry is starred, and SHALL be visibly dimmed when its entry is read. Read and starred SHALL be told apart by more than color alone.

#### Scenario: Starred read entry in the starred list
- **WHEN** the Starred filter shows an entry that is starred and read
- **THEN** its row shows the star marker and is dimmed
