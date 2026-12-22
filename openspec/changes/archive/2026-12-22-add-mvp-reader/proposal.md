# Proposal

## Why

The user reads RSS through a self-hosted Nextcloud News instance and needs an Android client whose read state stays in sync across devices and that surfaces the latest entries on the home screen via a widget. Existing readers often fail to display or cache images properly (webcomics in particular), so this app is built from the start around native, controllable rendering of entry content. This change delivers the smallest useful version — reader, widget, mark-as-read — to prove the sync and widget work end to end before the image-heavy features are added.

## What Changes

- New Android app (Kotlin, Jetpack Compose, Room, WorkManager, Glance), targeting a Pixel 10a on Android 17, licensed GPLv3.
- Login to the user's Nextcloud instance via Nextcloud Login Flow v2 using the phone's browser; the app waits until it regains focus before contacting Nextcloud. HTTPS only.
- Manual synchronization of feeds and unread items from the Nextcloud News API into a local database. Sync is triggered only by pull-to-refresh in the app or a refresh button in the widget header — no scheduled sync.
- An in-app entry list and a home-screen widget list, both showing unread entries from all feeds mixed in one list, ordered by publish date (newest first), each row showing entry title and feed source.
- An entry view showing title, publish date, feed source and content, rendered natively (not in a WebView). Images and attachments are loaded live with no caching.
- Opening an entry marks it read locally and queues the read-mark for delivery to Nextcloud, so marks made offline are not lost.
- A settings screen with account information and logout, app version, and a link to the GitHub repository.

### Out of scope (future phases)

1. **Usability** — swipe between entries, star/unstar, mark unread, unread/read/starred filters, per-feed lists.
2. **Offline & scheduled** — image caching (keep while unread or starred, delete otherwise), scheduled background sync.
3. **Per-feed config** — per-feed display modes (incl. page scraping) configured in the app and synced as a config file in Nextcloud; alt-text display option. Preceded by a survey of how the user's webcomic feeds structure their images.
4. **Webcomics** — image-first entry view with zoom, pan, two-finger move, fit/actual-size toggle.
5. **UI preferences** — widget font size, color, opacity; reader font size and color.
- Not yet assigned to a phase: a log view (sync failures, feed download issues) and a revisit of feed/parser error handling.
- Adding, removing or organizing feeds is permanently out of scope; this is done in Nextcloud.

## Capabilities

### New Capabilities

- `nextcloud-auth`: Connecting the app to a Nextcloud instance via Login Flow v2, storing the resulting app password, enforcing HTTPS, and logging out.
- `feed-sync`: Manually triggered synchronization of feeds and items from the Nextcloud News API into local storage, and delivery of queued read-marks back to the server.
- `entry-list`: The in-app list of unread entries across all feeds, its ordering, row content and pull-to-refresh.
- `entry-view`: Displaying a single entry's title, metadata and natively rendered content with live-loaded images, and marking it read on open.
- `home-widget`: The home-screen widget listing unread entries, its header refresh button, and opening an entry from the widget.
- `app-settings`: The settings screen with account information, logout, app version and repository link.

### Modified Capabilities

None — this is the first change in the project.

## Impact

- New Gradle build with four modules: `:domain` and `:nextcloud` (plain Kotlin/JVM, no Android dependencies), `:data` (Android library) and `:app` (Android application); GPLv3 `LICENSE` file at the repository root.
- Builds and tests run in the shared BuildContainers images (`android-emulator` for the devcontainer, `android` for CI); new `.devcontainer/devcontainer.json` and `.github/workflows/build.yml`.
- Test-first implementation with JaCoCo line and branch coverage reports prepared for SonarCloud, which the user configures later.
- Depends on the Nextcloud News API (v1-3) and Nextcloud Login Flow v2 on the user's self-hosted instance.
- Third-party libraries (all GPLv3-compatible): OkHttp, Retrofit, kotlinx.serialization, Jsoup, Coil 3, AndroidX (Compose, Room, WorkManager, Glance).
- UI implementation depends on a visual design produced in Claude Design after the architecture in `design.md` is defined.
