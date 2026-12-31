# Proposal

## Why

The app and the widget show text in one fixed size. The only way to change it is Android's font size, which changes every other app too. The in-flight change `add-reading-mode` makes the article text adjustable, but leaves the entry list, menus, settings and the widget as they are. This change brings forward the widget font size of roadmap phase 6 and adds the rest of the app, which the roadmap does not list.

## What Changes

- **Text size section in Settings:** a new section with two settings, "App" and "Widget". Each has five steps, 85 %, 100 %, 115 %, 130 % and 150 %, changed with a − and a + button. The default is 100 %, today's look. The system font size still applies on top.
- **App text size:** scales the text of the entry list, the source drawer, menus, dialogs, settings, licenses, login and the widget configuration screen. It applies at once, so the settings screen itself is the preview.
- **Widget text size:** scales all text in the widget. One setting applies to every placed widget, and the widgets are redrawn at once.
- **Compact rows:** a "Row spacing" section in Settings with two switches, "Compact entry list" and "Compact widget", both off by default. On, the rows of the entry list or of all widgets have less space in and between them. Added after the first test on the phone.
- **Layouts that grow:** top bars, buttons, the logout row and the widget's header get taller when their text needs it, so that nothing is cut off.
- All these settings survive restarts and logout.

### Out of scope

- The article page: its text, headings and header keep their own size, which `add-reading-mode` makes adjustable with "Text appearance". Two independent settings let the user keep a compact list with large article text, or the reverse.
- A text size per widget. One size for all is simpler; it can be added to the widget's configuration later.
- Typefaces, colors and opacity of the app and the widget: they stay in roadmap phase 6.
- The preview in the launcher's widget picker, which is a static layout and keeps the default size.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-settings`: new requirements for the text size section, the app text size, its limits, the row spacing section, and remembering these settings.
- `entry-list`: a new requirement for compact rows.
- `home-widget`: new requirements for the widget's text size and its compact rows.

All requirements are added and none is modified, so this change can be implemented and archived before or after `add-reader-usability`, `add-reading-mode` and `add-feed-display-modes`.

## Impact

- `:domain`: a `UiTextSize` with its steps; `ReaderSettings` gains `appTextSize`, `widgetTextSize`, `compactList` and `compactWidget`.
- `:data`: `DataStoreSettingsStore` stores them in the existing settings file. No migration is needed.
- `:app`: `NextRssTheme` scales its typography; both activities pass the stored size; the settings screen gains the section; the widget reads its size and is redrawn when it changes; fixed heights become minimum heights.
- Docs: `doc/architecture.adoc` (remembered choices, logout), `doc/android.adoc` (settings storage, theme, widget, settings screen).
- No new dependencies, network requests or database changes.
