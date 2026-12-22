# home-widget Specification

## Purpose

Shows the user's latest unread entries on the home screen and lets them refresh the list or open an entry directly from there.

## Requirements

### Requirement: Widget entry list
The widget SHALL show the same unread entries as the in-app entry list: all feeds mixed, ordered by publish date with the newest first, each row showing entry title and feed title. The list SHALL scroll when it has more entries than fit the widget.

#### Scenario: Widget matches the app
- **WHEN** the app's entry list shows a set of unread entries
- **THEN** the widget shows the same entries in the same order

#### Scenario: More entries than fit
- **WHEN** there are more unread entries than the widget's height can show
- **THEN** the user can scroll through them inside the widget

### Requirement: Header with refresh button
The widget SHALL have a header containing a refresh button. Pressing it SHALL trigger a sync as defined by feed-sync, the widget SHALL indicate that a sync is in progress, and SHALL show the updated list when it finishes.

#### Scenario: Refresh from widget
- **WHEN** the user presses the refresh button
- **THEN** the widget shows a progress state, a sync runs, and the widget shows the updated unread entries

#### Scenario: Refresh fails
- **WHEN** the sync started from the widget fails
- **THEN** the widget keeps its current entries and indicates that the last refresh failed

### Requirement: Open entry from widget
Tapping an entry row in the widget SHALL open the app directly in the entry view for that entry, and opening it SHALL mark it read as defined by entry-view. Navigating back from that entry view SHALL lead to the in-app entry list.

#### Scenario: Tap entry in widget
- **WHEN** the user taps an entry in the widget
- **THEN** the app opens showing that entry, and the entry is marked read

#### Scenario: Entry no longer available
- **WHEN** the user taps an entry that was removed locally since the widget was last drawn
- **THEN** the app opens to the entry list and informs the user that the entry is no longer available

### Requirement: Widget stays current
The widget SHALL update whenever the local set of unread entries changes, including after a sync from the app and after an entry is marked read.

#### Scenario: Entry read in the app
- **WHEN** the user opens an entry in the app and then returns to the home screen
- **THEN** the widget no longer shows that entry

### Requirement: Widget states
The widget SHALL show a distinct state when no account is connected (tapping it opens the login), and an empty state when there are no unread entries.

#### Scenario: Not logged in
- **WHEN** the widget is placed before the user has logged in
- **THEN** the widget shows that no account is connected, and tapping it opens the app's login

#### Scenario: Nothing unread
- **WHEN** there are no unread entries
- **THEN** the widget shows an empty state with the refresh button still available
