# Spec Delta

## ADDED Requirements

### Requirement: Text size section
The settings screen SHALL have a "Text size" section with one setting for the app and one for the widget. Each SHALL show its current size in percent and controls for the next smaller and the next larger size.

#### Scenario: Sizes shown
- **WHEN** the user opens settings without having changed a text size
- **THEN** the "Text size" section shows 100 % for the app and 100 % for the widget

#### Scenario: Independent sizes
- **WHEN** the user raises the widget's text size
- **THEN** the app's text size stays as it was

### Requirement: Text size steps
The text sizes of the app and the widget SHALL each have the steps 85 %, 100 %, 115 %, 130 % and 150 %, with 100 % as the default. The size SHALL apply on top of the system's font size.

#### Scenario: Next step
- **WHEN** a text size is 100 % and the user chooses the larger size
- **THEN** the text size is 115 %

#### Scenario: Limits
- **WHEN** a text size is 150 % or 85 %
- **THEN** the control for a larger or a smaller size, respectively, is disabled

### Requirement: App text size
The app's text size SHALL scale the text of every screen, menu and dialog of the app in proportion, except the article page of the entry view, whose text and header keep their own size. A change SHALL apply at once.

#### Scenario: Larger app text
- **WHEN** the user raises the app's text size from 100 % to 115 %
- **THEN** the settings screen shows its text 15 % larger at once, and so do the entry list, the source drawer and the menus

#### Scenario: Article text unchanged
- **WHEN** the app's text size is 150 % and the user opens an entry
- **THEN** the title, the header and the content of the article have the same size as with 100 %, and the entry view's menu is larger

### Requirement: Text fits at every size
At every text size, bars, buttons and rows of the app SHALL grow with their text, so that no line of text is cut off vertically and every control stays reachable.

#### Scenario: Largest text
- **WHEN** the app's text size is 150 % and the system's font size is 200 %
- **THEN** the text of the top bars, buttons and settings rows is not cut off vertically, and every control can be reached, by scrolling where needed

### Requirement: Remembered text sizes
The app SHALL remember the text sizes of the app and the widget across app restarts. Logout SHALL keep them. The app SHALL NOT show its screens in the default size before it shows them in the remembered size.

#### Scenario: App restarted
- **WHEN** the user set the app's text size to 130 % and restarts the app
- **THEN** the first screen shown has the text size 130 %

#### Scenario: Logout
- **WHEN** the user set the text sizes to 115 % and logs out
- **THEN** the login screen and the widgets still have the text size 115 %

### Requirement: Row spacing section
The settings screen SHALL have a "Row spacing" section with a switch for a compact entry list and one for compact widgets. Both SHALL be off by default, SHALL be independent of each other, and SHALL be kept across app restarts and logout.

#### Scenario: Off by default
- **WHEN** the user opens settings without having changed the row spacing
- **THEN** both switches are off

#### Scenario: Independent switches
- **WHEN** the user turns on "Compact widget"
- **THEN** "Compact entry list" stays off

#### Scenario: Row spacing remembered
- **WHEN** the user turns on both switches, logs out and restarts the app
- **THEN** both switches are still on
