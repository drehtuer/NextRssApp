# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: Widget entry list`
- TO: `### Requirement: Widget shows its own list`

## MODIFIED Requirements

### Requirement: Widget shows its own list
Each widget SHALL show the entries of its own list: a state filter (Unread or Starred) and a source (all feeds, one folder or one feed), as defined by entry-filters. Rows SHALL be ordered like the in-app list and show the entry title, the feed title and a star marker for starred entries. The list SHALL scroll when it has more entries than fit the widget.

#### Scenario: Widget matches the app
- **WHEN** a widget's list is the unread entries of the folder "Comics" and the app shows the same list
- **THEN** the widget shows the same entries in the same order

#### Scenario: More entries than fit
- **WHEN** a widget's list has more entries than the widget's height can show
- **THEN** the user can scroll through them inside the widget

#### Scenario: Two widgets
- **WHEN** one widget shows all unread entries and another shows the starred entries
- **THEN** each widget shows its own list and refreshes on its own data

### Requirement: Header with refresh button
The widget SHALL have a header containing the name of its list and a refresh button. Pressing the refresh button SHALL trigger a sync as defined by feed-sync, the widget SHALL indicate that a sync is in progress, and SHALL show the updated list when it finishes. Tapping the name SHALL open the app showing the widget's list.

#### Scenario: Refresh from widget
- **WHEN** the user presses the refresh button
- **THEN** the widget shows a progress state, a sync runs, and the widget shows the updated entries of its list

#### Scenario: Refresh fails
- **WHEN** the sync started from the widget fails
- **THEN** the widget keeps its current entries and indicates that the last refresh failed

#### Scenario: Header name
- **WHEN** a widget shows the starred entries of the feed "Example Comic"
- **THEN** its header names the feed "Example Comic" and the Starred filter

#### Scenario: Open the list from the header
- **WHEN** the user taps the name in the header of a widget that shows the folder "Comics"
- **THEN** the app opens showing the same list as the widget

### Requirement: Widget stays current
Every widget SHALL update whenever the entries of its list change on the device, including after a sync and after an entry is read, marked unread, starred or unstarred.

#### Scenario: Entry read in the app
- **WHEN** the user opens an entry in the app that an Unread widget shows, and then returns to the home screen
- **THEN** that widget no longer shows the entry

#### Scenario: Entry starred in the app
- **WHEN** the user stars an entry in the app and returns to the home screen
- **THEN** a Starred widget whose source contains the entry shows it

### Requirement: Widget states
The widget SHALL show a distinct state when no account is connected (tapping it opens the login), and an empty state when its list has no entries.

#### Scenario: Not logged in
- **WHEN** the widget is placed before the user has logged in
- **THEN** the widget shows that no account is connected, and tapping it opens the app's login

#### Scenario: Nothing unread
- **WHEN** an Unread widget's list has no entries
- **THEN** the widget shows a "nothing unread" empty state with the refresh button still available

#### Scenario: Nothing starred
- **WHEN** a Starred widget's list has no entries
- **THEN** the widget shows a "nothing starred" empty state with the refresh button still available

## ADDED Requirements

### Requirement: Choosing the widget's list
When the user places a widget, the app SHALL ask which list it shows: the state filter (Unread or Starred) and the source (all feeds, a folder or a feed), with all unread entries preselected. Cancelling SHALL place the widget with all unread entries.

#### Scenario: Place a widget for one feed
- **WHEN** the user places a widget and chooses Unread and the feed "Example Comic"
- **THEN** the widget shows the unread entries of "Example Comic"

#### Scenario: Place a widget without choosing
- **WHEN** the user places a widget and cancels the choice
- **THEN** the widget shows all unread entries

#### Scenario: Placed while logged out
- **WHEN** the user places a widget before logging in
- **THEN** only "all feeds" can be chosen as the source, because no folders or feeds are known yet

### Requirement: Changing the widget's list
The user SHALL be able to change the list of a placed widget through the launcher's widget settings, with the same choice as when placing it, preselecting the widget's current list. The widget SHALL show the new list at once. Cancelling SHALL keep the widget's current list.

#### Scenario: Reconfigure a widget
- **WHEN** the user opens a widget's settings and switches it from Unread to Starred
- **THEN** the widget shows the starred entries of its source

#### Scenario: Cancel reconfiguring a widget
- **WHEN** a widget shows the starred entries of the feed "Example Comic" and the user opens its settings and cancels
- **THEN** the widget still shows the starred entries of "Example Comic"

### Requirement: Widget whose source disappeared
When a widget's folder or feed no longer exists after a sync, the widget SHALL switch to all feeds, keep its state filter and name the new source in its header.

#### Scenario: Feed removed in Nextcloud
- **WHEN** a widget shows the feed A and A is removed in Nextcloud before the next sync
- **THEN** after the sync the widget shows all feeds with the same state filter
