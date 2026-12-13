# Spec Delta

## MODIFIED Requirements

### Requirement: Mark read on open
Opening an unread entry, from a list, from a widget or by swiping to it, SHALL mark it read as defined by feed-sync. The entry SHALL stay open and readable after being marked read. An entry the user marked unread SHALL NOT be marked read again until the user leaves the entry view.

#### Scenario: Opening an unread entry
- **WHEN** the user opens an unread entry
- **THEN** the entry is marked read and remains displayed until the user leaves it

#### Scenario: Swiping to an unread entry
- **WHEN** the user swipes to an unread entry
- **THEN** that entry is marked read

#### Scenario: Swiping back to an entry marked unread
- **WHEN** the user marks an entry unread, swipes to the next entry and swipes back
- **THEN** the entry is still unread

## ADDED Requirements

### Requirement: Star and unstar
The entry view SHALL show whether the entry is starred and SHALL offer an action that stars or unstars it. The change SHALL take effect on the device at once and be delivered to the server as defined by feed-sync.

#### Scenario: Star an entry
- **WHEN** the user stars an unstarred entry
- **THEN** the entry view shows it as starred and the entry appears in the Starred list

#### Scenario: Unstar an entry
- **WHEN** the user unstars a starred entry
- **THEN** the entry view shows it as not starred and the entry leaves the Starred list

### Requirement: Mark unread
The entry view SHALL offer an action that marks the open entry unread. The entry SHALL stay open, and it SHALL be unread in the lists when the user leaves it. The change SHALL be delivered to the server as defined by feed-sync.

#### Scenario: Mark unread and go back
- **WHEN** the user marks the open entry unread and goes back to the Unread list
- **THEN** the entry is listed as unread

### Requirement: Swipe between entries
The entry view SHALL let the user swipe sideways to the next or previous entry of the list the entry was opened from, in that list's order. The order of entries to swipe through SHALL stay the same while the entry view is open, even when entries are read or the list changes meanwhile.

#### Scenario: Swipe to the next entry
- **WHEN** the user opened the second entry of the Unread list and swipes to the next entry
- **THEN** the third entry of that list is shown

#### Scenario: Entries read while swiping
- **WHEN** the user opens the first entry of the Unread list, swipes to the second and swipes back
- **THEN** the first entry is shown again, although it is no longer unread

#### Scenario: End of the list
- **WHEN** the user is at the last entry of the list and swipes to the next
- **THEN** the last entry stays shown

#### Scenario: Opened from a widget
- **WHEN** the user opens an entry from a widget and swipes to the next entry
- **THEN** the next entry of that widget's list is shown

#### Scenario: Back after swiping
- **WHEN** the user swipes through several entries and presses Back
- **THEN** the list the entry view was opened from is shown

### Requirement: Open in browser
The entry view SHALL offer an action that opens the entry's web page in the browser. The action SHALL NOT be offered when the entry has no link.

#### Scenario: Open the entry's page
- **WHEN** the user chooses "open in browser" for an entry with a link
- **THEN** the entry's link opens in the browser

#### Scenario: Entry without a link
- **WHEN** an entry has no link
- **THEN** the entry view offers no "open in browser" action

### Requirement: Share
The entry view SHALL offer an action that shares the entry's title and link through the Android share sheet. The action SHALL NOT be offered when the entry has no link.

#### Scenario: Share an entry
- **WHEN** the user shares an entry titled "Episode 42" with the link `https://comic.example.org/episode-42`
- **THEN** the share sheet opens with the title and the link

### Requirement: Immersive reading mode
The entry view SHALL offer an immersive reading mode that hides the app bar, its actions and the system bars, so that only the entry's content is shown. While it is on, a single tap on the content outside links and images SHALL show the app bar and system bars until the next tap or scroll. The side margins SHALL stay.

#### Scenario: Turn immersive mode on
- **WHEN** the user turns on immersive mode
- **THEN** the app bar and the system bars are hidden and the content fills the screen

#### Scenario: Show the controls
- **WHEN** immersive mode is on and the user taps the content outside a link or image
- **THEN** the app bar and the system bars are shown

#### Scenario: Turn immersive mode off
- **WHEN** the user turns off immersive mode
- **THEN** the app bar and the system bars stay visible

### Requirement: Remembered reading mode
The app SHALL remember whether immersive mode is on, for every entry and across app restarts, until the user turns it off.

#### Scenario: Next entry in immersive mode
- **WHEN** immersive mode is on and the user swipes to the next entry
- **THEN** the next entry is shown in immersive mode

#### Scenario: App restarted
- **WHEN** immersive mode was on and the user restarts the app and opens an entry
- **THEN** the entry is shown in immersive mode
