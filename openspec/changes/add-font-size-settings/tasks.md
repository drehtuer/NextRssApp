# Tasks

Every task is test-first: write the tests from the spec scenarios, watch them fail, then implement until they pass. All Gradle commands run in the devcontainer with `devcontainer exec --workspace-folder . ./gradlew …`. When a task changes behaviour, the matching document in `doc/` changes in the same commit, and every AsciiDoc file must render without a warning.

## 1. Domain and persistence (`:domain`, `:data`)

- [x] 1.1 Tests, then implement `UiTextSize` with `factor`, `larger()` and `smaller()`, and `ReaderSettings.appTextSize` and `widgetTextSize` (design §1). Verify tests for every step in both directions, `null` at both ends, the default of 100 %, and that `loggedOut()` and `resolveLists()` keep both sizes.
- [x] 1.2 Tests on Robolectric, then extend `DataStoreSettingsStore` with `coerceInputValues` (design §2). Verify the round trip of both sizes across a restart, that a file without them reads as 100 %, and that an unknown size reads as 100 % while the widget lists in the same file are kept.
- [x] 1.3 Update "Remembered choices" and the logout in `doc/architecture.adoc`, and "Settings storage" in `doc/android.adoc`. Verify that both render without warnings.

## 2. App theme (`:app`)

- [x] 2.1 Tests, then implement `Typography.scaled(factor)` and the `textSize` parameter of `NextRssTheme` (design §3). Verify in `ThemeTest` that all slots scale in font size, line height and letter spacing, and that 100 % leaves the typography unchanged.
- [x] 2.2 Tests, then keep the article page at its own size (design §3). Verify a Compose UI test for "Article text unchanged": the measured header and body are equal at 100 % and 150 %, and the overflow menu's text is larger.
- [x] 2.3 Tests, then pass the stored size to the theme in `MainActivity` and `WidgetConfigActivity`, composing nothing until it is read (design §4). Verify with a settings store that emits late that no screen appears before the size is known and that the first one has it, for both activities.
- [x] 2.4 Update the theme section of `doc/android.adoc`: the scaling, the article's exception and the rule that text styles come from the theme only. Verify that it renders without warnings.

## 3. Layouts that grow (`:app`)

- [x] 3.1 Tests, then turn the fixed heights of the login buttons and the logout row into minimum heights (design §5). Verify Compose UI tests that they keep 48 dp and 56 dp at 100 %, and that their text is not cut off at 150 % with a system font size of 200 %.
- [x] 3.2 Tests, then implement `topBarHeight()` and use it for every top bar and for the entry view's content offset (design §5). Verify that it is 64 dp at 100 %, that the title fits at 150 % with a system font size of 200 %, that a long title is shortened to one line, and that in immersive mode the bar shown after a tap still covers no text.

## 4. Settings screen (`:app`)

- [x] 4.1 Tests, then add both sizes to `SettingsState` and the changes to `SettingsViewModel` (design §7). Verify view model tests that a change is stored, that the other size stays, and that nothing is stored at a limit.
- [x] 4.2 Tests, then add the "Text size" section to `SettingsScreen` (design §7). Verify Compose UI tests for "Sizes shown", "Independent sizes", "Next step", "Limits" and "Larger app text", and for the content descriptions of the four buttons.
- [x] 4.3 Add the section to the settings screen in `doc/android.adoc`. Verify that it renders without warnings.

## 5. Widget (`:app`)

- [x] 5.1 Tests, then give `WidgetContent` the text size and let its header grow (design §5 and §6). Verify Glance tests that header, rows, empty state and logged-out state scale, and that at 100 % the sizes are 16, 14 and 12 sp.
- [x] 5.2 Tests, then collect the size in `provideGlance` and add it to `AllWidgets` (design §6). Verify tests that a changed widget size triggers one redraw, that a changed app size triggers none, and that the first frame already has the stored size.
- [x] 5.3 Update the widget section of `doc/android.adoc` (size, redraws). Verify that it renders without warnings.

## 6. Compact rows

- [x] 6.1 Tests, then add `compactList` and `compactWidget` to `ReaderSettings` and the settings file (design §8). Verify the defaults, the round trip across a restart, and that logout and a sync keep both.
- [x] 6.2 Tests, then provide `LocalCompactRows` from the stored settings and use it in the entry list (design §8). Verify that a row is 72 dp high normally, lower but at least 48 dp when compact, that text fits at the largest size, and that the first list shown is compact.
- [x] 6.3 Tests, then add the "Row spacing" section with its two switches. Verify "Off by default" and "Independent switches", and that the view model stores each.
- [x] 6.4 Tests, then use `WidgetLook` in the widget (design §8). Verify that rows are lower when compact, that a change redraws the widgets once, and that the entry list's switch redraws none.
- [x] 6.5 Update `doc/architecture.adoc` and `doc/android.adoc`. Verify that they render without warnings.

## 7. Integration verification

- [x] 7.1 Run `./gradlew ktlintCheck detekt lint coverageReports :app:assembleDebug :app:assembleDebugAndroidTest`. Verify that all pass and that `UiTextSize` has full line and branch coverage.
- [x] 7.2 Run `./gradlew connectedDebugAndroidTest` on the API 37 emulator. Verify that all tests pass.
- [x] 7.3 On the Pixel 10a, go through every step for the app and for two placed widgets of different sizes, in Nova Launcher, once with the system's font size at its default and once at its largest. Verify that the widgets follow at once, that no text is cut off, that the sizes survive a restart, and which steps are useful. Also check both compact switches. Remove the steps that are not, with their tests and the specs' list, before archiving.

## Workflow follow-up

- Archive this change after the project's review requirements are satisfied. It does not depend on the order of the other open changes.
