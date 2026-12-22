# Design handoff: phase 1 on Cloudsync

The visual design for tasks 10.2 and 10.3, answering the brief in [design.md §13](../design.md). Everything a phase 1
state needs is in this document and the files next to it; the mock-ups show how it comes together.

- **Mock-ups:** the [NextRss phase 1 design](https://claude.ai/artifact/9s3S3J6iNJ7pmPdXxNg1D1) canvas. Its Screens
  page has every state of Login, Entry list, Entry view, Settings (with the log-out dialogs) and Licenses, light and
  dark; the Widget page has every widget state at three sizes and the picker preview; the Overview page has the
  component notes repeated below.
- **Design system:** [Cloudsync](https://claude.ai/artifact/X3aFsDXLL1qTFopup2nsA4), shared with NextAlarm and
  NextGallery. The tokens below are Cloudsync's; the ones marked *new* are proposed additions to it.
- **Files:** [`res/`](res/) holds resources ready to copy into `app/src/main/res/`; [`svg/`](svg/) holds the launcher
  icon as SVG for Cloudsync's Logos group.

The canvas is private to its owner until shared. Where it and this document disagree, this document wins.

## Decisions

| Question | Decision |
| --- | --- |
| Colour source | Cloudsync's fixed palette. No dynamic colour in phase 1. |
| "Server could not be reached" | Offline style: grey banner with `cloud_off`, not the error style. |
| Side margin | 16 dp on lists, settings and login (`space-4`); 24 dp on the entry view, for the reading measure. |
| Reading typeface | Roboto (`FontFamily.Default`) at reader sizes. No font file ships; the licenses screen is unchanged. |
| "Synced" and "read-marks waiting" | Not shown in phase 1. |

All copy stays as it is in `strings.xml`. One string is added, for the widget preview (see [Widget](#widget)).

## Theme

`NextRssTheme` stops using `dynamicLightColorScheme`/`dynamicDarkColorScheme` and builds fixed schemes from the table
below. Roles not listed keep their Material 3 baseline.

### Colours

| Compose role | Cloudsync token | Light | Dark |
| --- | --- | --- | --- |
| `primary` | `primary` | `#00639B` | `#99CBFF` |
| `onPrimary` | `on-primary` | `#FFFFFF` | `#003354` |
| `primaryContainer` | `primary-container` | `#CFE5FF` | `#004A76` |
| `onPrimaryContainer` | `on-primary-container` | `#001D33` | `#CFE5FF` |
| `secondary` | `secondary` | `#8A5100` | `#FFB870` |
| `onSecondary` | `on-secondary` | `#FFFFFF` | `#4A2800` |
| `secondaryContainer` | `secondary-container` | `#FFDCBE` | `#693C00` |
| `onSecondaryContainer` | `on-secondary-container` | `#2C1600` | `#FFDCBE` |
| `background`, `surface` | `surface` | `#F8F8F8` | `#121212` |
| `surfaceContainer` | `surface-container` | `#EDEDED` | `#1E1E1E` |
| `surfaceContainerHigh` | `surface-container-high` | `#E4E4E4` | `#2A2A2A` |
| `surfaceVariant` | `surface-variant` | `#E2E2E2` | `#303030` |
| `onBackground`, `onSurface` | `on-surface` | `#1B1B1B` | `#E6E6E6` |
| `onSurfaceVariant` | `on-surface-variant` | `#474747` | `#C6C6C6` |
| `outline` | `outline` | `#767676` | `#929292` |
| `outlineVariant` | `outline-variant` | `#C6C6C6` | `#474747` |
| `inverseSurface` | `inverse-surface` | `#303030` | `#E6E6E6` |
| `inverseOnSurface` | `inverse-on-surface` | `#F1F1F1` | `#303030` |
| `inversePrimary` | `inverse-primary` | `#99CBFF` | `#00639B` |
| `error` | `sync-error` | `#A3161A` | `#FF8E84` |
| `onError` | `on-sync-error` | `#FFFFFF` | `#690005` |
| `errorContainer` | `sync-error-container` | `#FFDAD6` | `#93000A` |
| `onErrorContainer` | `on-sync-error-container` | `#410002` | `#FFDAD6` |
| `scrim` | `scrim` | `#000000` | `#000000` |

Set `surfaceContainerLowest`, `surfaceContainerLow` and `surfaceContainerHighest` to `surface`, `surfaceContainer` and
`surfaceContainerHigh` so no Material default with a tint shows up.

The sync colours go into a `SyncColors` class provided by a `LocalSyncColors` `CompositionLocal`, as Cloudsync asks:

| Property | Token | Light | Dark |
| --- | --- | --- | --- |
| `ok` | `sync-ok` | `#1E6E3C` | `#7FD99A` |
| `okContainer` | `sync-ok-container` | `#C8EFD2` | `#0B3D1E` |
| `active` | `sync-active` | = `primary` | = `primary` |
| `offline` | `sync-offline` | `#5E5E5E` | `#ABABAB` |
| `offlineContainer` | `sync-offline-container` | `#E4E4E4` | `#303030` |
| `error` | `sync-error` | `#A3161A` | `#FF8E84` |
| `errorContainer` | `sync-error-container` | `#FFDAD6` | `#93000A` |
| `onErrorContainer` | `on-sync-error-container` | `#410002` | `#FFDAD6` |

### Type

Roboto through `FontFamily.Default`, sizes in sp.

| Typography slot | Cloudsync style | Size / line height | Weight |
| --- | --- | --- | --- |
| `displaySmall` | display | 36 / 44 | 400 |
| `headlineSmall` | headline | 24 / 32 | 400 |
| `titleLarge` | title (top app bar) | 18 / 24 | 500 |
| `titleMedium` | (widget header, list empty title) | 16 / 24 | 500 |
| `bodyLarge` | body-large | 16 / 24 | 400 |
| `bodyMedium` | body | 14 / 20 | 400 |
| `labelLarge` | (button labels) | 14 / 20 | 500 |
| `labelMedium` | label | 12 / 16 | 500 |

*New* reading styles for the entry body only, in a `ReaderTypography` object next to the theme:

| Style | Size / line height | Weight | Colour |
| --- | --- | --- | --- |
| `body` | 17 / 28 | 400 | `onSurface` |
| `h1` | 28 / 36 | 400 | `onSurface` |
| `h2` | 24 / 32 | 400 | `onSurface` |
| `h3` | 20 / 28 | 500 | `onSurface` |
| `h4` | 18 / 26 | 500 | `onSurface` |
| `h5` | 16 / 24 | 500 | `onSurface` |
| `h6` | 14 / 20, letter spacing 0.1 | 500 | `onSurfaceVariant` |
| `code` (inline) | 15, `FontFamily.Monospace` | 400 | `onSurface` on `surfaceContainerHigh` |

### Shapes and spacing

| Shapes slot | Cloudsync radius | dp | Used by |
| --- | --- | --- | --- |
| `extraSmall` | *new* `radius-xs` | 4 | inline code |
| `small` | `radius-sm` | 8 | text fields, snackbar |
| `medium` | `radius-md` | 12 | banners, images, widget rows |
| `large`, `extraLarge` | `radius-lg` | 28 | dialogs, widget background |

Buttons keep Material 3's full (stadium) shape. Spacing is on the 4 dp grid: 4, 8, 16, 24.

`ScreenPadding` (24 dp) splits into `ScreenPadding = 16.dp` for lists, settings and login and `ReadingPadding = 24.dp`
for the entry view.

## Components

Touch targets are at least 48 dp everywhere. Icon-only controls keep their existing spoken labels.

| Part | Specification |
| --- | --- |
| Top app bar | 64 dp, `surface`, title in `titleLarge` `onSurface`, icons `onSurfaceVariant`. Switches to `surfaceContainer` when content scrolls under it. |
| Buttons | 48 dp high. Filled: `primary` / `onPrimary`. Outlined: 1 dp `outline`, label `primary`. Text: label `primary`. Destructive text button: label `error`. Labels `labelLarge`. Disabled: Material defaults. |
| Text field | `OutlinedTextField`, 56 dp, `shapes.small`, border `outline`, label `onSurfaceVariant`. Focused 2 dp `primary`. Error 2 dp `error`, label `error`, supporting text in `bodyMedium` `error` with a 18 dp `error` icon before it. |
| Progress | `CircularProgressIndicator` 24 dp, `primary` on a `primaryContainer` track, followed by its text in `bodyLarge` `onSurfaceVariant`, 16 dp apart. |
| Sync banner | Under the top bar: 8 dp vertical and 16 dp side margin, `shapes.medium`, padding 12 × 16 dp, icon then text 12 dp apart, text `bodyMedium`. See the table below. |
| List row | Min 72 dp, padding 12 × 16 dp. Entry title `bodyLarge` `onSurface`, at most 3 lines with ellipsis; `(untitled)` in `onSurfaceVariant`. Feed title `bodyMedium` `onSurfaceVariant`, 1 line, 4 dp below. Divider 1 dp `outlineVariant`, inset 16 dp on the left. |
| Pull-to-refresh | Material 3 indicator: 40 dp `surfaceContainerHigh` disc, `primary` arc. |
| Empty list | Centred, 120 dp above the true centre: `ic_rss_feed` at 40 dp `onSurfaceVariant`, 16 dp, "Nothing unread" `titleMedium`, 8 dp, "Pull down to refresh." `bodyMedium` `onSurfaceVariant`. |
| Snackbar | `inverseSurface`, `shapes.small`, text `bodyMedium` `inverseOnSurface`, 16 dp side margin. |
| Entry header | Feed title `labelMedium` `primary`; 8 dp; entry title `headlineSmall`; 8 dp; date and author joined by " · " in `bodyMedium` `onSurfaceVariant`; a rule with 24 dp above and below. |
| Paragraph | `ReaderTypography.body`, 16 dp after. Bold, italic as text styles; links `primary`, underlined. |
| Heading | `h1` to `h6`; 8 dp extra space above, 16 dp below. |
| Lists | Bullet and number in `onSurfaceVariant`, 24 dp indent per nesting level, items in reader body, 16 dp after the list. |
| Block quote | 4 dp bar in `primaryContainer` (*new* `quote-bar`), 16 dp to the content, text `onSurfaceVariant`; holds any block. |
| Inline code | `ReaderTypography.code` on `surfaceContainerHigh`, `shapes.extraSmall`, 4 dp horizontal padding. |
| Horizontal rule | 1 dp `outlineVariant`, 24 dp above and below. |
| Image | Content width, aspect ratio kept, `shapes.medium` clip, 16 dp after. |
| Image loading | 200 dp high (was 160), `surfaceVariant`, `ic_image` 40 dp `onSurfaceVariant` centred, no shimmer. |
| Image failed | Min 72 dp, `errorContainer`, padding 12 × 16, `ic_broken_image` and "The image could not be loaded." in `onErrorContainer`, 12 dp apart. |
| Attachment | Outlined button, full width, `ic_attach_file` 18 dp then the label, 8 dp apart. |
| Entry loading | `CircularProgressIndicator` 40 dp, centred 120 dp above the true centre. |
| Settings section | Label in `labelMedium` `primary`, padding 8 × 16. Sections separated by a 1 dp `outlineVariant` divider inset 16 dp. |
| Settings row | Padding 12 × 16. Headline `bodyLarge`, value `bodyMedium` `onSurfaceVariant` 2 dp below. The repository row ends with `ic_open_in_new` in `onSurfaceVariant`. |
| Log out row | 56 dp, `ic_logout` and "Log out" in `bodyLarge`, both `error`, 16 dp apart. |
| Dialogs | `AlertDialog`, `surfaceContainerHigh`, `shapes.extraLarge`, padding 24, no title; message `bodyLarge`; buttons are text buttons, right-aligned, Cancel in `primary`, Log out and Log out anyway in `error`. Working: progress and "Logging out…" in one row. Offline: `ic_cloud_off` in `SyncColors.offline` before "The server cannot be reached.", then the unsent and password lines in `bodyMedium` `onSurfaceVariant`. |
| Licenses | Notice `bodyMedium` `onSurfaceVariant`, padding 8 × 16. "Third-party libraries" as a settings section label; library rows as settings rows (name, licence). The GPL text in `bodyMedium` `onSurfaceVariant`, no longer monospaced. |
| Login | No top bar. 48 dp from the top inset, "Connect to Nextcloud" in `headlineSmall`, then 24 dp between blocks; the button group sits at the bottom, full width, 8 dp apart. Waiting and expired states show a 64 dp circle (`primaryContainer` with `ic_open_in_browser`, or `surfaceContainerHigh` with `ic_timer_off`) above the message in `bodyLarge`. "The login is not finished yet." is a banner in `surfaceContainer` with `ic_info`; a failed check adds the offline or error banner below it. |

### Sync banner per situation

| Situation | Background | Icon, colour | Text colour | Copy |
| --- | --- | --- | --- | --- |
| Server not reached | `offlineContainer` | `ic_cloud_off`, `offline` | `onSurface` | `error_unreachable` |
| Server error | `errorContainer` | `ic_sync_problem`, `error` (light) / `onErrorContainer` (dark) | `onErrorContainer` | `entries_sync_failed` |
| Login rejected | `errorContainer` | as above | `onErrorContainer` | `entries_reconnect_message`, text button `entries_reconnect` in `onErrorContainer` |

In dark, `sync-error` on its container is only 4.2:1, so the banner icon uses `onErrorContainer` there.

## Icons

Material Symbols Rounded, weight 400, unfilled, 24 dp, as vector drawables in [`res/drawable/`](res/drawable/). They
are white like today's and get their colour from the `tint` of the `Icon` that shows them.

| Drawable | Where |
| --- | --- |
| `ic_arrow_back` | top bar back (replaces today's file) |
| `ic_settings` | entry list top bar (replaces today's file) |
| `ic_refresh` | widget header (replaces today's file) |
| `ic_error` | login field error (replaces today's file) |
| `ic_sync_problem` | sync banners, widget failure indicator |
| `ic_cloud_off` | offline banner, offline log-out dialog |
| `ic_sync`, `ic_cloud_done` | not used in phase 1; part of Cloudsync's set |
| `ic_rss_feed` | empty list |
| `ic_image`, `ic_broken_image` | image loading and failed |
| `ic_attach_file` | attachment button |
| `ic_open_in_browser`, `ic_timer_off`, `ic_info` | login waiting, expired, not finished |
| `ic_logout` | settings log-out row |
| `ic_open_in_new` | settings repository row |

Copy only the ones the code uses, so lint does not flag unused resources.

## Widget

Glance, so everything below is boxes, rows, text, images and the list. Wrap the content in
`GlanceTheme(colors = ColorProviders(light = lightScheme, dark = darkScheme))` with the same schemes as the app.

| Part | Specification |
| --- | --- |
| Background | `surface` (*new* `widget-background`), corner radius `android.R.dimen.system_app_widget_background_radius`, padding 4 dp top, 8 dp sides and bottom. |
| Header | 48 dp row. "NextRss" 16 sp medium `onSurface`, 8 dp start padding, opens the app. Then, after a failed refresh, `ic_sync_problem` 20 dp in `error`. Then the refresh button: `ic_refresh` 24 dp `onSurfaceVariant` in a 48 dp target, replaced during a sync by a 18 dp progress indicator in `primary`. |
| Rows | `LazyColumn`, 4 dp between rows. Each row `surfaceContainer` (*new* `widget-row`), corner radius 12 dp, padding 10 × 12 dp. Title 14 sp medium `onSurface`, at most 2 lines; `(untitled)` in `onSurfaceVariant`. Feed 12 sp `onSurfaceVariant`, 1 line, 2 dp below. |
| Nothing unread | "Nothing unread" 14 sp `onSurfaceVariant`, centred in the space below the header. |
| Not logged in | No refresh button. `ic_cloud_off` 24 dp `onSurfaceVariant` above `widget_logged_out` 14 sp `onSurface`, centred, 8 dp apart; the whole area opens the login. |
| Starting | The header without the refresh button, nothing below. |

The sizes in `widget_info.xml` stay. The mock-ups show small (180 × 184 dp), default (276 × 280 dp) and tall (276 ×
460 dp).

### Picker preview

`widget_preview.xml` keeps its structure and takes the widget's look: background `@color/widget_background` with a
28 dp rounded shape, header text `@color/widget_on_surface` 16 sp medium, refresh tint
`@color/widget_on_surface_variant`, and the two rows as `@color/widget_row` boxes with 12 dp corners, 4 dp apart. The
colours are in [`res/values/colors.xml`](res/values/colors.xml) and
[`res/values-night/colors.xml`](res/values-night/colors.xml). The second row reads "Episode 41": add
`<string name="widget_preview_title_2">Episode 41</string>`.

## Launcher icon

Candidate A, "Feed page": feed arcs rising from a white page on the `primary` background. Copy:

- [`res/drawable/ic_launcher_background.xml`](res/drawable/ic_launcher_background.xml)
- [`res/drawable/ic_launcher_foreground.xml`](res/drawable/ic_launcher_foreground.xml)
- [`res/drawable/ic_launcher_monochrome.xml`](res/drawable/ic_launcher_monochrome.xml), the themed-icon layer with the
  dot and arcs cut out
- [`res/mipmap-anydpi/ic_launcher.xml`](res/mipmap-anydpi/ic_launcher.xml)

and set `android:icon="@mipmap/ic_launcher"` and `android:roundIcon="@mipmap/ic_launcher"` on `<application>`. minSdk 37
needs no raster fallbacks. NextRss sends no notifications, so there is no notification icon.

## Verifying

- The existing Compose UI, Robolectric and Glance tests still pass; tests that assert colours or the 24 dp padding are
  updated to the values here.
- Screenshots of every phase 1 state in light and dark match the canvas.
- On the Pixel 10a: the launcher shows the icon in round and themed form, and the widget picker shows the new preview
  in both themes.
- [doc/android.adoc](../../../../../doc/android.adoc) describes the theme, the icons and the widget look once applied.
