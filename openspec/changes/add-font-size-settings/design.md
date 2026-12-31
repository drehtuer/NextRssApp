# Design

## Context

See [proposal.md](proposal.md) for the motivation. The code this builds on:

- **Settings.** `ReaderSettings` (`:domain`) is stored as one JSON file by `DataStoreSettingsStore` (`encodeDefaults`, `ignoreUnknownKeys`). A value that does not fit, such as an unknown enum name, counts as a broken file, which resets *all* settings.
- **App.** Every text style on screen comes from `MaterialTheme.typography`, set once in `NextRssTheme` from `NextRssTypography`, or from `ReaderTypography` (the entry body). No screen uses its own `sp` value. `NextRssTypography` overrides eight slots; the others, such as `titleSmall` in the drawer, keep Material's baseline. `EntryPage` takes the article's header from `MaterialTheme.typography` too.
- **Widget.** `WidgetContent` has literal sizes (12, 14 and 16 sp). `provideGlance` collects `container.widgetState(id)`, and `WidgetUpdates` calls `updateAll()` whenever `container.allWidgets` changes.
- **Fixed heights.** `TopBarHeight` (64 dp, also the content offset in immersive mode), the login buttons (48 dp), the logout row (56 dp) and the widget's header (48 dp).

## Goals / Non-Goals

**Goals:**

- One place in the app and one in the widget where the size is applied, so a new screen follows it without extra work.
- At 100 %, every pixel is as it is today.

**Non-Goals:**

- Scaling icons, paddings or touch targets.
- Sharing a type with `add-reading-mode` (see decision 1).

## Decisions

### 1. `UiTextSize` in `:domain`

```text
  UiTextSize   P85  P100  P115  P130  P150      percent, factor = percent / 100
               larger(), smaller()              the next step, or null at the end
  ReaderSettings.appTextSize     = P100
  ReaderSettings.widgetTextSize  = P100
```

`null` at the end is what disables a button, so the UI decides nothing. `loggedOut()` and `resolveLists()` copy the settings and therefore keep both values; tests pin that.

*Alternative:* reuse `TextSize` of `add-reading-mode` (75 % to 175 %). Its range is meant for reading, and is to be changed after a test on the phone. Sharing it would tie both changes together in order and in range. Rejected.

### 2. Storage tolerates unknown values

Two new keys in `settings.json`; a missing key means the default. The serializer gains `coerceInputValues = true`, so that a step that is removed later falls back to its default instead of resetting the widgets' lists with it. `add-reading-mode` plans the same flag; whichever comes first adds it.

### 3. The app scales the typography, not the density

`NextRssTheme` gets a `textSize: UiTextSize` parameter and passes `NextRssTypography.scaled(factor)` to `MaterialTheme`. `scaled` multiplies the font size, line height and letter spacing of *all* slots, the ones with Material's baseline included; at 100 % it returns the same object. Menus and dialogs inherit the theme.

`EntryPage` wraps the article in a `MaterialTheme` with the unscaled `NextRssTypography`, which keeps its header at the article's size. Top bar and menu are outside the page and scale. `add-reading-mode` later scales the article, header included, from its own setting, so nothing is scaled twice.

*Alternative:* raise `fontScale` in `LocalDensity`. It is one line, but it also scales the article, would multiply with "Text appearance", and bypasses Android's non-linear font scaling. Rejected.

### 4. No first frame in the wrong size

`MainActivity` and `WidgetConfigActivity` collect the size with `null` as the initial value and compose nothing until it is read. `NextRssNavigation` already does the same while the account is loading, so this adds no new kind of wait. The settings store always emits: a file that cannot be read gives the defaults.

### 5. Heights become minimums

- Login buttons and the logout row: `height` becomes `heightIn(min = …)`.
- Top bar: Material's `TopAppBar` needs a height up front. `topBarHeight()` is a composable that returns the larger of 64 dp and the height of the bar's text plus its padding, computed from the scaled line height of `titleLarge` with `LocalDensity`, which includes the system font size. All bars go through `NextRssTopBar`, whose title gets `maxLines = 1` with an ellipsis, because a long title in a large size would otherwise wrap out of the bar. `EntryScreen` uses the same value for its content offset.
- Widget header: Glance has no minimum height. The row wraps its content; the 48 dp refresh button or progress box keeps it at 48 dp, and a 48 dp high spacer does so in the states without a button.

### 6. The widget's size travels beside its state

`WidgetContent(state, textSize)` multiplies its literal sizes by the factor through one helper. `provideGlance` collects the size from the settings next to `widgetState(id)` and waits for both before it provides content. `AllWidgets` gains `textSize`, so that `WidgetUpdates` redraws on a change without a second trigger; for that, `allWidgets` maps the settings to lists and size before `distinctUntilChanged()`. The app text size is not part of it, so changing it redraws no widget.

*Alternative:* put the size into `WidgetState`. That state says *what* is shown and is decided from account, list and sync; mixing appearance in would change its state table for nothing. Rejected.

### 7. The settings section

A "Text size" section between "Account" and "About", with a row each for "App" and "Widget": the label, a − button, the percent and a + button. The buttons are 48 dp and have content descriptions that name the setting ("Larger app text"). The percent is announced as a live region, so TalkBack reads the new value. `SettingsViewModel` exposes both sizes in `SettingsState` and stores a change with `settings.update`.

### 8. Compact rows

`ReaderSettings` gains `compactList` and `compactWidget`, both false by default. Only spacing changes, never text or icons:

| | Normal | Compact |
| --- | --- | --- |
| Entry list: row's minimum height, vertical padding, title to feed | 72, 12, 4 dp | 48, 4, 0 dp |
| Widget: row's vertical padding, title to feed, gap between rows | 10, 2, 4 dp | 6, 0, 2 dp |

A row of the entry list stays at least 48 dp high, Material's touch target. `NextRssTheme(settings)` provides `LocalCompactRows` together with the text size, so the list never appears in the other spacing first. In the widget, `WidgetLook(textSize, compact)` replaces the text size of decision 6 in `WidgetContent`, `AllWidgets` and the container.

*Alternative:* one switch for both. The app and the widget have separate text sizes for the same reason: the widget is short of space, the app is not. Rejected.

## Risks / Trade-offs

- [150 % on top of a system font size of 200 % leaves little room] → Heights grow and screens scroll; long titles are still shortened with an ellipsis, as today. Robolectric tests cover the combination, and task 7.3 checks it on the phone.
- [Until `add-reading-mode` is implemented, the article text cannot be changed in the app at all] → Accepted; that setting is fully planned there.
- [A larger widget text shows fewer entries] → It is the user's choice, and the list scrolls.
- [A future screen sets its own `sp` size and does not scale] → `doc/android.adoc` states the rule: text styles come from the theme only.

## Migration Plan

No migration: missing keys mean 100 %. A rollback to an older build ignores the new keys.

## Open Questions

- Whether all five steps are useful on the phone. Task 7.3 tries them; the list is one enum, so removing a step changes neither the approach nor the other tasks.
