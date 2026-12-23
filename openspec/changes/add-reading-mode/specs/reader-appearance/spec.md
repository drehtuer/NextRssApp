# Spec Delta

## Purpose

Lets the user adjust how the entry view sets text, its size, line spacing and width, so that articles read well on the phone's screen, and remembers the choice for every entry.

## ADDED Requirements

### Requirement: Text appearance sheet
The entry view SHALL offer "Text appearance" in its overflow menu. It SHALL open a sheet over the lower part of the screen with the text size, the line spacing, the text width and "Reset", while the current entry stays visible above it.

#### Scenario: Open the sheet
- **WHEN** the user chooses "Text appearance" in the entry view's overflow menu
- **THEN** a sheet with text size, line spacing, text width and "Reset" opens and the entry stays visible above it

### Requirement: Text size
The text size SHALL have seven steps, 75 %, 85 %, 100 %, 115 %, 130 %, 150 % and 175 %, with 100 % as the default. It SHALL scale the content's text, headings, lists, quotes and the entry header in proportion, on top of the system's font size setting.

#### Scenario: Larger text
- **WHEN** the user raises the text size from 100 % to 130 %
- **THEN** the entry's text and headings are shown 30 % larger and the text reflows to the screen width

#### Scenario: Limits
- **WHEN** the text size is 175 % or 75 %
- **THEN** the control offers no larger or no smaller step

### Requirement: Line spacing
The line spacing SHALL be compact, normal or relaxed, with normal as the default. Normal SHALL be the line spacing the entry view uses without this setting.

#### Scenario: Relaxed lines
- **WHEN** the user chooses relaxed line spacing
- **THEN** the lines of the entry's text are set further apart than with normal

### Requirement: Text width
The text width SHALL be wide, normal or narrow, with normal as the default. Wide SHALL use smaller side margins than normal, so more of the screen holds text; narrow SHALL use larger ones. Every width SHALL keep the text out of the system's edge gesture areas.

#### Scenario: Wide text
- **WHEN** the user chooses the wide text width
- **THEN** the text spans more of the screen's width than with normal, and still keeps a margin on both sides

### Requirement: Changes apply at once
A change in the sheet SHALL apply to the entry behind the sheet immediately, without closing the sheet and without moving the entry to another position than the paragraph the user was reading.

#### Scenario: Live preview
- **WHEN** the user raises the text size while reading the middle of an entry
- **THEN** the entry behind the sheet shows the larger text at once and still shows the paragraph that was on screen

### Requirement: Remembered text appearance
The app SHALL remember the text appearance for every entry and across app restarts. Logout SHALL keep it.

#### Scenario: Next entry
- **WHEN** the user set the text size to 130 % and swipes to the next entry
- **THEN** the next entry is shown at 130 %

#### Scenario: App restarted
- **WHEN** the user set relaxed line spacing and restarts the app
- **THEN** entries are shown with relaxed line spacing

### Requirement: Reset text appearance
"Reset" SHALL return the text size, the line spacing and the text width to their defaults.

#### Scenario: Reset
- **WHEN** the text size is 150 %, the spacing relaxed and the width narrow, and the user chooses "Reset"
- **THEN** the text size is 100 %, the spacing normal and the width normal
