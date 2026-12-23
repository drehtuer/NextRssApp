# Proposal

## Why

On the phone, phase 2's immersive mode turned out to be less than the user expected from a reading mode: it only hides the bars. Comics that are small, blurry or taller than the screen (xkcd, Oglaf, Penny Arcade pages) cannot be enlarged, a tap on an image does nothing, and the text has one fixed size, line spacing and margin. This change makes the entry view a reader for both: a full-screen image viewer with zoom and pan, and adjustable text. It brings forward the zoomable comic view of roadmap phase 5 and the reader part of phase 6, because these are what the user misses most in daily reading.

## What Changes

- **Image viewer:** tapping an image in the entry view opens it full screen on a dark background, fitted to the screen. Pinch zooms around the fingers and two fingers move the image while zooming. A drag pans the zoomed image. A double tap zooms in at the tapped point and back out to the fitted size. The image's title or alt text (xkcd's hover text) is shown as a caption. A single tap hides or shows the caption and the close button. At the fitted size, a horizontal swipe moves to the entry's next or previous image. Back or the close button returns to the entry at the same scroll position. A pinch on an image in the entry view, in reading mode or outside it, zooms that image right where it is and carries on in the viewer, so two-finger zoom works without a tap first. The viewer uses the image that is already loaded, so nothing is downloaded twice and nothing is stored on disk. Zoom replaces the idea of asking sites for larger image variants (such as xkcd's `_2x`), which this change deliberately does not do.
- **Linked images:** an image inside a link opens the viewer like any other image. The viewer then offers "Open link", which opens the link in the browser. Today such an image does nothing.
- **Reading mode** replaces the immersive mode. It still hides the app bar and the system bars, a tap on the text still brings the controls back, and the app still remembers the mode. In addition, the header shrinks to the title and one line with the feed and date, and images span the full screen width, so comics use the whole display. **BREAKING (UI):** the overflow menu item "Immersive reading" becomes "Reading mode". The stored preference carries over.
- **Text appearance:** a "Text appearance" sheet in the entry view's overflow menu sets the text size (seven steps, 75 % to 175 %, to be narrowed or widened after a test on the phone), the line spacing (compact, normal, relaxed) and the text width (wide, normal, narrow). Changes apply at once to the entry behind the sheet, the app remembers them for all entries and across restarts, and "Reset" returns to the defaults. The defaults are today's look. The system font size still applies on top.
- **Less clutter:** tracking pixels, images that declare a width and height of 1 pixel or less, are dropped from the content.

### Out of scope

- Fetching the comic or the full article from the entry's web page (Penny Arcade, Oglaf, "reader view"). It needs per-feed configuration and is drafted separately as `add-feed-display-modes` (roadmap phase 4).
- Larger image variants guessed from URLs, such as xkcd's `_2x`.
- Fonts, colors and themes of the reader, and the widget's appearance: roadmap phase 6.
- Saving images, sharing an image, rotating the screen into landscape for the viewer.
- Removing site-specific boilerplate such as "The post … appeared first on …": that is per-feed configuration (phase 4).

## Capabilities

### New Capabilities

- `image-viewer`: the full-screen image viewer: opening it from an image, fit, pinch zoom, pan, double tap, caption, the link of a linked image, paging through the entry's images, and closing back to the entry.
- `reader-appearance`: the reader's text settings (size, line spacing, width), how they apply to the entry view, and how they are remembered and reset. Widget appearance can join this capability in phase 6.

### Modified Capabilities

The requirements "Immersive reading mode" and "Remembered reading mode" are added to `entry-view` by the in-flight change `add-reader-usability`, which therefore has to be archived before this change.

- `entry-view`: "Immersive reading mode" is renamed to "Reading mode" and gains the compact header, full-width images and the image tap. "Remembered reading mode" follows the new name. "Links open outside the app" covers linked images. "Scrollable content" lets images in reading mode span the full width. "Native content rendering" drops tracking pixels.

## Impact

- `:domain`: an image zoom model (fit scale, scale limits, pan bounds, focus-preserving pinch, double-tap target) and an image viewer state machine (fitted or zoomed, controls shown or hidden, the image index); `ImmersiveMode` renamed to `ReadingMode`; `ReaderSettings` gains `TextAppearance`; the parser drops tracking pixels and exposes the images of an entry in order for the viewer.
- `:data`: `DataStoreSettingsStore` reads and writes the text appearance; the existing `immersive` key is kept as the reading mode's key, so no data migration is needed.
- `:app`: an image viewer route over the entry view with Compose gesture handling; tappable images in the entry page; a "Text appearance" bottom sheet; reader typography and margins computed from `TextAppearance`; the compact header and full-width images in reading mode.
- Visual design: the image viewer, the text appearance sheet and the reading mode layout go to Claude Design, together with the phase 2 handoff that is still open.
- Docs: `doc/architecture.adoc` (the reading mode and image viewer state machines, screen transitions), `doc/android.adoc` (the viewer route, gestures, the sheet, settings keys).
- No new third-party libraries are planned: zoom and pan are built from Compose's `detectTransformGestures` and `detectTapGestures` on top of the `:domain` model, so the behavior is unit-tested on the JVM.
