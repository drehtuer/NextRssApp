# Spec Delta

## ADDED Requirements

### Requirement: Compact entry list
While "Compact entry list" is on, the rows of the entry list SHALL have less space in and between them, with the same content and text size. A row SHALL stay at least 48 dp high.

#### Scenario: More entries on the screen
- **WHEN** the user turns on "Compact entry list" and returns to the entry list
- **THEN** each row is lower than before and shows the same title, feed and star

#### Scenario: Compact from the start
- **WHEN** "Compact entry list" is on and the app starts
- **THEN** the entry list appears with compact rows, without showing the normal spacing first
