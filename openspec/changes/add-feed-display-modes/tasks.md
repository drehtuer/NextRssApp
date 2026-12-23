# Tasks

Every task is test-first: write the tests from the spec scenarios, watch them fail, then implement until they pass. All Gradle commands run in the devcontainer with `devcontainer exec --workspace-folder . ./gradlew …`. When a task changes behaviour, the matching document in `doc/` changes in the same commit, and every AsciiDoc file must render without a warning.

## 1. Prerequisites

- [ ] 1.1 Archive `add-reading-mode` (and before it `add-reader-usability`). Verify that `openspec list --specs` lists `image-viewer` and `reader-appearance`.
- [ ] 1.2 Run the webcomic survey against the user's News tables: for every feed, whether its items carry an image, and for those that do not, the image on the entry's page and a selector for it. Save one page per such feed as a local fixture outside version control. Verify that the survey names Penny Arcade and Oglaf with a selector each, and that `git status` shows no saved page.

## 2. Domain (`:domain`)

- [ ] 2.1 Tests, then implement `FeedDisplay`, `DisplayMode` and `ReaderSettings.feedDisplay` with `withFeedDisplay` and `dropRemovedFeeds(feeds)` (design §2). Verify the default for an unknown feed, and that `dropRemovedFeeds` keeps existing feeds and drops removed ones.
- [ ] 2.2 Tests, then implement `PageImages.extract` (design §3) against small hand-written pages in the repository and the survey's local pages. Verify every "Selector" scenario, `srcset` fallback, relative and `http://` URLs, duplicates, `alt`/`title`, `NothingFound` and `InvalidSelector`.
- [ ] 2.3 Tests, then add the `PageFetcher` interface and its scripted fake in `testFixtures`, and combine in `LoadEntry` with `PageState` (design §5). Verify the "Image from page", "Page failures" and "New feed" scenarios with the fake, that the text is emitted before the fetch completes, and that no fetch happens for "Feed content" or an entry without link.
- [ ] 2.4 Tests, then call `dropRemovedFeeds` after a successful sync next to `resolveLists()`. Verify the "Feed removed" scenario, and that a failed sync keeps the settings.
- [ ] 2.5 Update the content pipeline section of `doc/architecture.adoc` with the page step and `PageState`. Verify that it renders without warnings.

## 3. Persistence and network (`:data`, `:app`)

- [ ] 3.1 Tests on Robolectric, then store `feedDisplay` in `DataStoreSettingsStore`. Verify the round trip, a file without the key, an unknown mode read as `FEED_CONTENT`, and that logout keeps it.
- [ ] 3.2 Tests against MockWebServer with TLS, then implement the OkHttp `PageFetcher` (design §4). Verify that the request has no Authorization header and no cookie, that `http://` is upgraded, that a redirect to `http://` fails, and the size, time and content-type limits.
- [ ] 3.3 Wire the fetcher in `AppContainer` and document it in `doc/android.adoc` (the client, its limits, no disk). Verify that it renders without warnings.

## 4. UI (`:app`)

- [ ] 4.1 Tests, then show `PageState` in the entry view: a placeholder while loading, the page images opening in the image viewer, and the notice with the link to the page on failure. Verify the Compose UI tests for "Penny Arcade comic", "Offline" and "Selector finds nothing".
- [ ] 4.2 Tests, then implement `FeedsRoute`, `FeedDisplayRoute`, the "Feeds" entry in settings and the long press in the drawer (design §6). Verify the Compose UI tests for "Open the feed settings", "From the drawer", "Change the mode" and "App restarted".
- [ ] 4.3 Tests, then implement "Try it" with the unsaved setting. Verify the Compose UI tests for "Selector works" and "Selector fails", an invalid selector, and that nothing is stored before "Save".
- [ ] 4.4 Update the screens of `doc/architecture.adoc` and `doc/android.adoc`, and add the survey's table of known selectors to the documentation. Verify that they render without warnings.

## 5. Visual design (Claude Design)

- [ ] 5.1 Hand the feed list, the feed settings with "Try it", and the entry view's loading and failure states to Claude Design, and apply the handoff. Verify that the Compose UI tests still pass and that screenshots of every new state match the handoff.

## 6. Integration verification

- [ ] 6.1 Run `./gradlew ktlintCheck detekt lint coverageReports :app:assembleDebug :app:assembleDebugAndroidTest` and `./gradlew connectedDebugAndroidTest` on the API 37 emulator. Verify that all pass and that `PageImages`, `FeedDisplay` and the `LoadEntry` combination have full line and branch coverage.
- [ ] 6.2 On the Pixel 10a against the user's instance, set Penny Arcade and Oglaf to "Image from page" with the survey's selectors. Verify that their comics show and zoom in the image viewer, that an entry opened offline shows the notice, and that other feeds make no page requests.

## Workflow follow-up

- Archive this change after the project's review requirements are satisfied. It must be archived after `add-reading-mode`.
- Later changes: syncing the feed settings through a config file in Nextcloud, and an "Article from page" mode if the full-text proxies turn out not to be enough.
