# nextcloud-auth Specification

## Purpose

Connects the app to the user's self-hosted Nextcloud instance through browser-based login, keeps the resulting credentials, and lets the user disconnect again.

## Requirements

### Requirement: Server URL entry
The app SHALL ask for the Nextcloud server URL when no account is configured. The app MUST accept only `https://` URLs and MUST reject any other scheme with an explanatory message.

#### Scenario: HTTPS URL accepted
- **WHEN** the user enters `https://cloud.example.org` and starts login
- **THEN** the app proceeds to the browser login step

#### Scenario: Plain HTTP rejected
- **WHEN** the user enters `http://cloud.example.org`
- **THEN** the app does not contact the server and shows a message that only HTTPS is supported

#### Scenario: Missing scheme
- **WHEN** the user enters `cloud.example.org` without a scheme
- **THEN** the app treats it as `https://cloud.example.org`

#### Scenario: Fixed HTTPS prefix
- **WHEN** the server URL field has focus or contains an address
- **THEN** the app shows a fixed `https://` in front of the address, so that only the address is entered

#### Scenario: Pasted HTTPS URL
- **WHEN** the user pastes `https://cloud.example.org` into the server URL field
- **THEN** the field shows `cloud.example.org` after the fixed `https://`, and login proceeds with `https://cloud.example.org`

### Requirement: Browser-based login
The app SHALL authenticate using Nextcloud Login Flow v2: it initiates the flow on the server and opens the returned login page in the phone's browser. The user's Nextcloud password MUST NOT be entered into the app.

#### Scenario: Login page opens in browser
- **WHEN** the user starts login with a valid server URL
- **THEN** the app opens the Nextcloud login page in the phone's browser

#### Scenario: Server is not a Nextcloud instance
- **WHEN** the server does not respond to the Login Flow v2 initiation as Nextcloud does
- **THEN** the app shows an error and stays on the server URL step

### Requirement: Wait for return to the app
After opening the browser, the app SHALL NOT poll Nextcloud for the login result until the app is back in the foreground. On returning, it SHALL check for the login result and either complete login or offer to retry or reopen the browser.

#### Scenario: Login completed in browser
- **WHEN** the user grants access in the browser and returns to the app
- **THEN** the app obtains the credentials, stores them, and shows the entry list

#### Scenario: Returned without completing login
- **WHEN** the user returns to the app without granting access
- **THEN** the app shows that login is not finished, with options to check again or reopen the browser

#### Scenario: Login token expired
- **WHEN** the user returns after the login flow has expired on the server
- **THEN** the app informs the user and offers to start login again

### Requirement: Credential storage
The app SHALL store the server URL, login name and app password obtained from the login flow in app-private storage, encrypted at rest, and SHALL use them for all subsequent requests.

#### Scenario: Credentials survive restart
- **WHEN** the user has logged in and the app is restarted
- **THEN** the app opens directly to the entry list without asking to log in

### Requirement: HTTPS-only communication
All communication with the Nextcloud instance and all content loading SHALL use HTTPS. The app MUST NOT fall back to unencrypted HTTP.

#### Scenario: Certificate invalid
- **WHEN** the server presents a certificate that the device does not trust
- **THEN** the connection fails and the app shows a connection error without sending credentials

### Requirement: Logout
The app SHALL allow the user to log out. On logout the app SHALL attempt to deliver queued read-marks, revoke its app password on the server, then delete stored credentials and all local feeds, entries and queue data, return to the server URL step, and show a logged-out state in the widget.

#### Scenario: User logs out while online
- **WHEN** the user confirms logout in settings and the server is reachable
- **THEN** queued read-marks are delivered, the app password is revoked on the server, local data is deleted, the app shows the server URL step, and the widget shows that no account is connected

#### Scenario: User logs out while offline
- **WHEN** the user confirms logout and the server is not reachable
- **THEN** the app warns that unsent read-marks will be lost and the app password stays valid on the server, and logs out locally only if the user confirms

### Requirement: Rejected credentials
When the server rejects the stored credentials (for example because the app password was revoked in Nextcloud), the app SHALL inform the user and offer to log in again.

#### Scenario: App password revoked
- **WHEN** a sync request is answered with an authentication failure
- **THEN** the app shows that the account must be reconnected and offers to start login again
