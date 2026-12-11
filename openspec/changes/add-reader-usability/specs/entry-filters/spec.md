# Spec Delta

## Purpose

Defines which entries a list contains: a state filter (unread, read or starred) combined with a source (all feeds, one folder or one feed). The in-app entry list and the home-screen widgets share these rules.

## ADDED Requirements

### Requirement: State filters
A list SHALL show entries in exactly one of three states. Unread shows the unread entries. Read shows the read entries kept on the device. Starred shows the starred entries, read or unread. Unread is the default.

#### Scenario: Unread filter
- **WHEN** the Unread filter is chosen
- **THEN** the list shows every unread entry of the source and no read entry

#### Scenario: Read filter
- **WHEN** the Read filter is chosen
- **THEN** the list shows the read entries of the source that are kept on the device, and no unread entry

#### Scenario: Starred filter
- **WHEN** the Starred filter is chosen and the source has a starred read entry and a starred unread entry
- **THEN** the list shows both entries

### Requirement: Sources
A list SHALL be limited to one source: all feeds, one folder (the entries of all feeds in that folder) or one feed. All feeds is the default.

#### Scenario: Folder source
- **WHEN** the source is the folder "Comics", which contains the feeds A and B
- **THEN** the list shows the entries of A and B that match the state filter, and no entries of other feeds

#### Scenario: Feed source
- **WHEN** the source is the feed A
- **THEN** the list shows only entries of A that match the state filter

### Requirement: Unread counts per source
Each source SHALL have an unread count: the number of unread entries it contains on the device. The counts SHALL change as soon as an entry is read or marked unread on the device, and after each sync.

#### Scenario: Count after reading
- **WHEN** the feed A has 3 unread entries and the user opens one of them
- **THEN** the counts of A, of A's folder and of all feeds each drop by one

### Requirement: Order in every list
Every list SHALL be ordered by publish date with the newest entry first, whatever its filter and source. Entries with the same publish date SHALL keep a stable order across refreshes.

#### Scenario: Starred list order
- **WHEN** the Starred filter shows a starred entry from 2025 and one from 2026
- **THEN** the 2026 entry is listed first

### Requirement: Source that disappeared
When the chosen folder or feed no longer exists after a sync, the list SHALL switch to all feeds and keep its state filter.

#### Scenario: Feed removed in Nextcloud
- **WHEN** the list shows the feed A and A is removed in Nextcloud before the next sync
- **THEN** after the sync the list shows all feeds with the same state filter
