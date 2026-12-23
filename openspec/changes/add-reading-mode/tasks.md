# Tasks

Every task is test-first: write the tests from the spec scenarios, watch them fail, then implement until they pass. All Gradle commands run in the devcontainer with `devcontainer exec --workspace-folder . ./gradlew …`. When a task changes behaviour, the matching document in `doc/` changes in the same commit, and every AsciiDoc file must render without a warning.

## 1. Prerequisite

- [ ] 1.1 Archive `add-reader-usability` once its open tasks are done or deliberately carried over (`openspec archive add-reader-usability`). Verify that `openspec show entry-view --type spec` lists "Immersive reading mode" and "Remembered reading mode", and that `openspec validate add-reading-mode --strict` no longer reports that the RENAMED source is missing.

## 2. Domain: reading mode and content (`:domain`)

- [ ] 2.1 Rename `ImmersiveMode`, `ImmersiveState` and `ImmersiveEvent` to `ReadingMode`, `ReadingState` and `ReadingEvent`, and `ReaderSettings.immersive` to `readingMode` with `@SerialName("immersive")` (design §6), with their tests and every caller, and no behaviour change. Verify that the 12 (state, event) tests still pass under the new names and that `doc/architecture.adoc` and `doc/android.adoc` use the new names.
- [ ] 2.2 Tests, then drop tracking pixels in `HtmlContentParser`: an `img` whose declared `width` and `height` both parse to 1 or less (design §8). Verify the "Tracking pixel" scenario, and that an image with only one of the attributes, or with a CSS size, is kept.
- [ ] 2.3 Tests, then add `OpenedEntry.images`: every `ContentBlock.Image` in content order, quotes included, with the enclosure where `EntryContent` puts it, and the index of a given block. Verify tests for an entry without images, with one, with several, with an image in a quote and with an image enclosure.

## 3. Domain: image viewer (`:domain`)

- [ ] 3.1 Tests, then implement `ImageZoom` (design §3): `fit`, `pinch`, `drag`, `doubleTap` and `clamp`. Verify the tests for the fit of a wide, a tall and a small image; that the focus point stays under the fingers; both scale limits; the pan bounds at each edge and centering on an axis where the image is smaller; and the double-tap target for a tall and a wide image and back to fit.
- [ ] 3.2 Tests, then implement the `ImageViewer` state machine (design §4). Verify a test for every (state, event) pair, the ignored ones included, plus the first and last image, an entry with one image, and the start state (fitted, controls shown, at the tapped index).
- [ ] 3.3 Add the `ImageViewer` state machine and the reading mode (renamed, with its new layout) to `doc/architecture.adoc` as Mermaid diagrams. Verify that it renders without warnings.

## 4. Domain and persistence: text appearance (`:domain`, `:data`)

- [ ] 4.1 Tests, then implement `TextAppearance`, `TextSize` (with `larger()` and `smaller()`), `LineSpacing` and `TextWidth` with their values (design §7), and `ReaderSettings.text` with the defaults and `withText`/reset. Verify the "Text size" limits, the defaults equal to today's 17/28 sp and 24 dp, and "Reset".
- [ ] 4.2 Tests on Robolectric, then extend `DataStoreSettingsStore`: the round trip of `text`, a file without `text` read as the defaults, an unknown enum value read as its default, and a phase 2 file with `"immersive": true` read as reading mode on. Verify those tests, and that logout keeps the text appearance.
- [ ] 4.3 Update the settings section of `doc/android.adoc` (the `text` object, the `immersive` key kept for the reading mode). Verify that it renders without warnings.

## 5. Entry view (`:app`)

- [ ] 5.1 Tests, then make images tappable once loaded (design §5) and request them at their original size, capped at 4096 px (design §2). Verify the Compose UI tests that a tap on a loaded image reports its index, that a tap on a loading or failed image does nothing, that neither sends `TAP_CONTENT`, and a test of the request size.
- [ ] 5.2 Tests, then implement the reading mode's layout: the compact header and full-width images while `ReadingState.reading` (design §6), and "Reading mode" in the overflow menu. Verify the Compose UI tests for the scenarios "Turn immersive mode on", "Turn immersive mode off", "Comic in reading mode" and "Tap on an image in reading mode".
- [ ] 5.3 Tests, then derive `ReaderTypography` and the side margin from `TextAppearance`, and collect `settings.text` in the entry view. Verify Compose UI tests that a larger size, relaxed spacing and each width change the measured text and margin, that the header scales, and that the first visible item stays after a change.
- [ ] 5.4 Tests, then implement the "Text appearance" sheet: size stepper, spacing and width choices, "Reset", each change stored at once. Verify the Compose UI tests for every reader-appearance scenario, including the disabled stepper at 75 % and 175 %.
- [ ] 5.5 Tests, then implement the pinch on an image in the entry view (design §5): zoom in place while two fingers are down, the viewer opened at that transform on release above scale 1, back to its place otherwise, and no pager swipe or scroll during the pinch. Verify Compose UI tests with injected two-finger input for "Pinch on a comic in the entry view" and "Pinch that ends small", in reading mode and outside it, and that one-finger scrolling and swiping still work over an image.
- [ ] 5.6 Update the entry view section of `doc/android.adoc` (tappable and pinchable images, reading mode layout, the text appearance sheet) and the screens and transitions of `doc/architecture.adoc`. Verify that both render without warnings.

## 6. Image viewer (`:app`)

- [ ] 6.1 Tests, then implement the viewer overlay in `EntryScreen` (design §1): opened at the tapped index, dark background, system bars hidden, `BackHandler` and the close button returning to the same entry and scroll position, the pager not swiping while it is open, and the reading mode state unchanged. Verify the Compose UI tests for "Tap on a comic", "Back from the viewer" and "Opening does not change the entry".
- [ ] 6.2 Tests, then implement the gestures on top of `ImageZoom` and `ImageViewer`: pinch with two-finger move, one-finger pan, double tap, single tap toggling the controls, and horizontal swipes between images only when fitted. Verify Compose UI tests with injected touch input (as in the link tap test) for each image-viewer scenario of zoom, pan, double tap and paging.
- [ ] 6.3 Tests, then implement the caption (title, else alt) and "Open link" for a linked image, opened with `ACTION_VIEW`. Verify the Compose UI tests for "xkcd title text", "Hide the controls", "Comic linked to its page", "Image without link" and "Tap on a linked image".
- [ ] 6.4 Tests, then make the viewer read the image from the entry view's `ImageLoader` memory cache, falling back to a new HTTPS request on a miss. Verify a Robolectric test with a counting fake fetcher that opening the viewer makes no second request, and that an `http://` URL is still requested as `https://`.
- [ ] 6.5 Add the image viewer to `doc/android.adoc` (overlay, gestures, image cache) and to the screens of `doc/architecture.adoc`. Verify that both render without warnings.

## 7. Visual design (Claude Design)

- [ ] 7.1 Hand the brief to Claude Design: the image viewer (fitted, zoomed, controls hidden, caption, "Open link"), the reading mode's compact header and full-width images, and the text appearance sheet. Verify that the brief covers every new state.
- [ ] 7.2 Apply the handoff. Verify that the Compose UI tests still pass, and that screenshots of every new state match the handoff.

## 8. Integration verification

- [ ] 8.1 Run `./gradlew ktlintCheck detekt lint coverageReports :app:assembleDebug :app:assembleDebugAndroidTest` and `./gradlew connectedDebugAndroidTest` on the API 37 emulator. Verify that all pass, and that `ImageZoom`, `ImageViewer`, `ReadingMode` and `TextAppearance` have full line and branch coverage.
- [ ] 8.2 On the Pixel 10a, update over the phase 2 build with immersive mode on. Verify that entries open in reading mode and that the text appearance starts at the defaults.
- [ ] 8.3 On the Pixel 10a against the user's instance: open an xkcd comic, zoom into a panel until it is readable, pan, double-tap, read the title text and use "Open link"; open a tall comic and an entry with several images and swipe through them. Verify that zoomed comics are sharp, that Back returns to the same place, and that the edge back gesture closes the viewer.
- [ ] 8.4 On the Pixel 10a, read a long text entry at 130 % with relaxed spacing and wide text, swipe to the next entry and restart the app. Verify that the setting stays and that the text never reaches into the edge gesture areas.
- [ ] 8.5 On the Pixel 10a with the user, read text entries at every size step from 75 % to 175 %, each with every width. Verify which steps are useful, record the result in `doc/android.adoc`, and remove the steps that are not, with their tests and the spec's list, before archiving.
- [ ] 8.6 On the Pixel 10a, pinch an xkcd comic and a full-width comic in reading mode directly in the entry. Verify that it zooms under the fingers, opens the viewer without a jump, and that a pinch back to small leaves the entry as it was.

## Workflow follow-up

- Archive this change after the project's review requirements are satisfied. It must be archived after `add-reader-usability`.
- The webcomics whose feed lacks the comic (Penny Arcade, Oglaf) are drafted separately in `add-feed-display-modes`, which also needs the webcomic survey before it is implemented.
