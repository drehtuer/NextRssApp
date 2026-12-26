# Design brief: phase 2, reader usability

The brief for Claude Design (tasks 10.1 and 10.2). It extends the phase 2 rows of the screen inventory in [add-mvp-reader's design.md §13](../archive/2026-12-22-add-mvp-reader/design.md) with everything the [specs](specs/) of this change add. All of it is already built from the existing theme components and works, so this is a visual pass: it changes how things look, not what they do.

## What to build on

- **Design system:** [Cloudsync](https://claude.ai/artifact/X3aFsDXLL1qTFopup2nsA4), shared with NextAlarm and NextGallery.
- **Phase 1:** the [handoff](../archive/2026-12-22-add-mvp-reader/handoff/README.md) and its [canvas](https://claude.ai/artifact/9s3S3J6iNJ7pmPdXxNg1D1). Its tokens, type, shapes, margins, banners and widget look stay as they are. Phase 2 adds to them.
- **Icons:** Material Symbols Rounded, weight 400, 24 dp, tinted where they are shown.
- **Device:** Google Pixel 10a, Android 17, edge to edge, gesture navigation, light and dark. The home screen is Nova Launcher.

## Constraints

- Color is never the only signal for selected, read, starred or active.
- Touch targets are at least 48 dp. Icon-only controls keep their spoken labels.
- Layouts must hold at 200 % font size and with long feed and folder names.
- The fixed Cloudsync palette, no dynamic color. No new font or library.
- The widget is Glance: boxes, rows, columns, text, images and one list. No custom drawing, no animation.
- Sideways swipes in the entry view belong to the pager, and the screen edges to the system's back gesture.

## Surfaces and states

Every row is needed in light and dark. "Today" is what the app shows now, as a starting point and not a requirement.

### Entry list

| Element | States | Today |
| --- | --- | --- |
| Top bar title | "All feeds", a folder name, a feed title, a title too long for the bar | menu icon, title, settings icon |
| Filter control | Unread, Read or Starred active | full-width segmented buttons under the top bar, a checkmark on the active one |
| Row | unread; read; unread and starred; read and starred; untitled; 3-line title | unread titles in medium weight, read ones in regular weight and `onSurfaceVariant`; a 20 dp `primary` star at the end |
| Empty state | nothing unread, nothing read, nothing starred | feed icon, or a star outline for Starred; title; "Pull down to refresh." |
| Filter control with a banner | server not reached, server error, login rejected | the phase 1 banner between the filter control and the rows |

### Drawer

| Element | States | Today |
| --- | --- | --- |
| Sheet | with folders and feeds; before the first sync (only "All feeds"); longer than the screen | "NextRss" as heading, one scrolling list |
| "All feeds", folder, feed in a folder, feed without a folder | normal, selected, pressed; long name | inbox, folder or feed icon; feeds in a folder indented by 24 dp; the selected row is bold with a checkmark in place of its icon |
| Unread count | 0, one digit, four digits | plain number at the end, 0 included |

### Entry view

| Element | States | Today |
| --- | --- | --- |
| Star | starred, not starred | filled or outlined star in the top bar |
| Mark unread | available (the entry is read), not available (it is unread) | icon after the star, disabled while the entry is unread |
| Open in browser | shown; absent when the entry has no link | icon after mark unread |
| Overflow menu | with Share; without it when the entry has no link; immersive reading on or off | Share, then "Immersive reading" with a checkmark while on |
| Swipe between entries | at rest, between two entries, at the first and last entry | the plain pager, with no hint that swiping is possible |

### Immersive reading mode

| Element | States | Today |
| --- | --- | --- |
| Off | app bar and system bars shown | as phase 1 |
| Hidden | only the content, 24 dp side margins kept; text entry and image entry; top and end of the content near the camera cutout and the gesture bar | the top bar slides away, the system bars are hidden |
| Shown | app bar and system bars back after a tap, until the next tap or scroll | the top bar slides in |

### Widget

| Element | States | Today |
| --- | --- | --- |
| Header | all feeds, a folder, a feed; Unread or Starred; long name; refreshing; last refresh failed | name in 16 sp medium, the filter below it in 12 sp, then the failure icon and refresh |
| Row | normal, starred, untitled | the phase 1 row, a `primary` star at the end |
| Empty state | nothing unread, nothing starred | centered text, refresh still available |
| Sizes | small (180 × 184 dp), default (276 × 280 dp), tall (276 × 460 dp) | as phase 1 |
| Picker preview | light and dark | the phase 1 preview: "NextRss" and no filter line, where the widget now shows its list and filter |

Not logged in and starting are unchanged from phase 1.

### Widget configuration screen

Opened by the launcher when a widget is placed, and later from the widget's settings.

| Element | States | Today |
| --- | --- | --- |
| Screen | placing a new widget ("all unread" preselected); changing a placed one (its list preselected) | title "Widget list", back arrow, "Cancel" and "Done" at the bottom |
| State choice | Unread or Starred selected | section "Show", radio buttons |
| Source choice | all feeds, a folder or a feed selected; more sources than fit | section "From", radio buttons, feeds in a folder indented by 24 dp, no counts |
| Logged out | only "All feeds" can be chosen | info banner "Log in to choose a folder or a feed." |
| Loading | the account is still being read | empty content, "Done" disabled |

## Questions for the design

1. What are the filters and empty states called? The Read filter only holds the recently read entries: "Read" or "Recently read"? The app says "Nothing read recently".
2. Should the drawer hide a count of 0?
3. Does swiping between entries need a hint, such as a position ("3 of 24") or a peek of the next entry?
4. Is an unread title in medium weight, against regular for read ones, enough of a difference next to the color?
5. Should the picker preview show the new header ("All feeds" and "Unread") instead of "NextRss"?

## What the handoff should contain

As in phase 1: a README with the decisions, the component specifications with their tokens and sizes, and any new icons as vector drawables, stored in `handoff/` next to this file; and a canvas with every state above in light and dark. Text changes are given as `strings.xml` entries. Where the canvas and the README disagree, the README wins.

## Coverage of the specs

| Spec | Where it is in this brief |
| --- | --- |
| entry-filters: state filters, sources, unread counts, order, disappeared source | Filter control, drawer; order and a disappeared source have no look of their own |
| entry-list: chosen list, empty state, source, state filter, title, read and starred rows | Entry list, drawer |
| entry-view: star, mark unread, swipe, open in browser, share | Entry view |
| entry-view: immersive reading mode, remembered mode | Immersive reading mode |
| feed-sync | no new surface; the banners are from phase 1 |
| home-widget: own list, header, states | Widget |
| home-widget: choosing and changing the list | Widget configuration screen |
