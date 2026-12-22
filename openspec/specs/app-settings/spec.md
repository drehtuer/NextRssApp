# app-settings Specification

## Purpose

Gives the user one place to see which Nextcloud account is connected, log out, and find information about the app such as its version, license and source repository.

## Requirements

### Requirement: Settings access
The settings screen SHALL be reachable from the entry list.

#### Scenario: Open settings
- **WHEN** the user selects settings from the entry list
- **THEN** the settings screen is shown

### Requirement: Account section
The settings screen SHALL show the connected server URL and login name, and SHALL offer logout as defined by nextcloud-auth. Logout SHALL require confirmation.

#### Scenario: Account shown
- **WHEN** the user opens settings while logged in
- **THEN** the server URL and login name are shown

#### Scenario: Logout needs confirmation
- **WHEN** the user selects logout
- **THEN** the app asks for confirmation before logging out

### Requirement: App version
The settings screen SHALL show the app's version name and version code as built.

#### Scenario: Version shown
- **WHEN** the user opens settings
- **THEN** the installed version name and code are shown

### Requirement: Repository link
The settings screen SHALL show a link to the app's GitHub repository that opens in the browser.

#### Scenario: Open repository
- **WHEN** the user taps the repository link
- **THEN** the GitHub repository page opens in the browser

### Requirement: License information
The settings screen SHALL state that the app is licensed under the GNU GPL v3 and SHALL make the license text and the licenses of included third-party libraries viewable.

#### Scenario: View licenses
- **WHEN** the user opens the license information
- **THEN** the GPLv3 notice and the third-party library licenses are shown
