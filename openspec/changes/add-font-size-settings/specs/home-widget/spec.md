# Spec Delta

## ADDED Requirements

### Requirement: Widget text size
Every widget SHALL show its text, including the header and the empty and logged-out states, in the widget text size chosen in the app's settings, on top of the system's font size. A change SHALL redraw all placed widgets at once. The header and the rows SHALL grow with their text, so that no line is cut off vertically.

#### Scenario: Larger widget text
- **WHEN** two widgets are placed and the user raises the widget's text size from 100 % to 130 %
- **THEN** both widgets show the text of their header and rows 30 % larger, without a sync and without being opened

#### Scenario: Header at the largest size
- **WHEN** the widget's text size is 150 %
- **THEN** the header shows the name of the list and its filter completely in height, and the refresh button stays usable

#### Scenario: App text size does not affect the widget
- **WHEN** the user changes the app's text size
- **THEN** the widgets' text keeps its size

#### Scenario: New widget
- **WHEN** the widget's text size is 115 % and the user places another widget
- **THEN** the new widget has the text size 115 %

### Requirement: Compact widget rows
While "Compact widget" is on, the rows of every widget SHALL have less space in and between them, with the same content and text size. A change SHALL redraw all placed widgets at once.

#### Scenario: Compact widget turned on
- **WHEN** two widgets are placed and the user turns on "Compact widget"
- **THEN** the rows of both widgets are lower and closer together, without a sync and without being opened

#### Scenario: Compact entry list does not affect the widget
- **WHEN** the user turns on "Compact entry list"
- **THEN** the widgets' rows keep their spacing
