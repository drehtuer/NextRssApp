# Design

## Context

This change builds on phase 2 as it is implemented (`add-reader-usability`, `doc/architecture.adoc`, `doc/android.adoc`). The parts it touches:

- **`:domain`.** `ImmersiveMode` is a pure state machine (`OFF`, `HIDDEN`, `SHOWN` × `TOGGLE`, `TAP_CONTENT`, `SCROLL`, `LEAVE`), tested for all 12 pairs. `ReaderSettings` holds `appList`, `immersive` and `widgetLists`. `HtmlContentParser` turns the body into `ContentBlock`s; `ContentBlock.Image` has `url`, `alt`, `title` and the `link` it is wrapped in. `EntryContent` adds the enclosure.
- **`:data`.** `DataStoreSettingsStore` stores `ReaderSettings` as JSON (`encodeDefaults`, `ignoreUnknownKeys`); a file that cannot be read means the defaults.
- **`:app`.** `EntryScreen` is a `HorizontalPager` of pages; each page is a `LazyColumn` with `ReadingPadding` (24 dp) on both sides and `ReaderTypography` (body 17/28 sp). `Image` is a `SubcomposeAsyncImage` with `ContentScale.FillWidth` that consumes its own taps, so a tap on it does nothing. The single Coil `ImageLoader` has no disk cache; `EntryScreen` clears its memory cache when the entry view is left. `SystemBarsEffect` hides and shows the system bars. In immersive mode the content starts `TopBarHeight` lower, so the bar shown after a tap covers nothing.

The project rules apply: decisions in `:domain`, thin Android classes, test-first, every state machine tested for every (state, event) pair, docs in the same commit.

## Goals / Non-Goals

**Goals:**

- Zoom and pan feel direct (the image stays under the fingers) and stay inside sensible bounds, with all of that geometry unit-tested on the JVM.
- The viewer shows the same bitmap the entry view loaded: no second download, no disk, sharp enough to zoom into.
- Text appearance is one small value in `ReaderSettings`, applied by the existing typography and margins.

**Non-Goals:**

- A general gallery: no saving, sharing or rotating images.
- Animated images beyond what Coil shows today.
- Per-feed or per-entry text settings.

## Decisions

### 1. The viewer is an overlay of the entry view, not a navigation route

The image viewer is drawn by `EntryScreen` above the pager, with its own `BackHandler`, while the entry view stays composed underneath.

*Why:* a separate route would take the entry view out of composition. That clears the image memory cache (the entry view's `DisposableEffect`), so the viewer would have to download the image again, and the pager, the scroll position and the reading mode state would have to be restored. As an overlay all of them simply stay. The overlay also takes every pointer event, so the pager cannot swipe to another entry while the viewer is open (image-viewer "Paging through the entry's images").

*Alternative:* a full-screen `Dialog`. It would also keep the entry composed, but a dialog window has its own insets and system bar handling, which duplicates `SystemBarsEffect`. Rejected.

### 2. Images are decoded at their original size, capped

The entry view requests every content image at its original size, capped at 4096 px on the longer side, and lets Compose scale it to the column width. The viewer then asks the same `ImageLoader` for the same request and finds it in the memory cache.

*Why:* Coil otherwise decodes an image at the size of its composable, so the cached bitmap is only as wide as the screen and a zoomed comic would be blurry. Requesting a larger size in the viewer would miss the cache and, without a disk cache, download again. On a cache miss (the entry was evicted) the viewer loads the image again over HTTPS, as the entry view would.

*Trade-off:* more memory per image. The cap bounds it, and the cache is cleared when the entry view is left.

### 3. Zoom geometry in `:domain`: `ImageZoom`

A pure model of the viewer's transform, independent of Compose:

```text
  Transform(scale, offset)       scale relative to the original pixels
  fit(image, viewport)           largest scale at which the whole image fits, centered
  pinch(t, factor, focus, pan)   scale by factor around focus, then move by pan, then clamp
  drag(t, delta)                 move, then clamp
  doubleTap(t, point)            fitted -> max(fill width, 2 x fit) around point; zoomed -> fit
  clamp(t)                       scale in [fit, 8 x fit]; offset so no gap appears at an edge,
                                 or centered on an axis where the image is smaller than the viewport
```

`:app` feeds it from `detectTransformGestures` (pinch, two-finger move, one-finger drag) and `detectTapGestures` (tap, double tap) and draws the image with `graphicsLayer`. The tests cover the fit of wide, tall and small images, focus preservation, both scale limits, the pan bounds on each edge and the double-tap targets.

### 4. Viewer state machine in `:domain`: `ImageViewer`

```text
  state: image index i of n, Fitted | Zoomed, controls shown | hidden
  events: Tap, DoubleTap, ZoomChanged(isFit), SwipeNext, SwipePrevious, Close

                 Tap              DoubleTap      ZoomChanged(fit)  SwipeNext        SwipePrevious    Close
  Fitted         toggle controls  -> Zoomed      (ignored)         i+1 (stays at    i-1 (stays at    -> closed
                                                                   last), Fitted    first), Fitted
  Zoomed         toggle controls  -> Fitted      -> Fitted         (ignored: pan)   (ignored: pan)   -> closed
```

The viewer opens `Fitted` with the controls shown. `ZoomChanged(false)` from a pinch moves `Fitted` to `Zoomed`. Swipes in `Zoomed` are pans, so the machine ignores them. Every (state, event) pair is tested, including the edges of the image list. `:app` keeps the index and the zoom state in `rememberSaveable`, so a configuration change keeps them.

The images come from `OpenedEntry.images`: every `ContentBlock.Image` of the blocks, including those inside quotes, in content order, with the enclosure where `EntryContent` placed it. The tapped image's position in that list is the start index.

### 5. Taps on images

`Image` replaces its tap-consuming `pointerInput` with a `clickable` that reports `onImage(index)` once the image has loaded; while loading or failed, it still consumes the tap and does nothing (image-viewer "Tap on an image that failed"). Because the tap is consumed, the reading mode's `TAP_CONTENT` is still not sent for it. A linked image no longer needs special handling in the entry view: the viewer shows "Open link" from `ContentBlock.Image.link`.

A pinch on an image in the entry view stays with that image: its `pointerInput` waits for a second finger, then consumes the transform, so neither the pager nor the `LazyColumn` sees it, and draws the image scaled around the fingers with `graphicsLayer`, above the neighbouring blocks (`zIndex`). The scale and offset come from the same `ImageZoom.pinch`, measured against the image's bounds in the entry. On release, a scale above 1 opens the viewer with the transform converted to the viewer's fitted geometry, so the image does not jump; a scale of 1 or less animates back. A single finger is left to the scroll and the pager, as today. Handing a running gesture to the overlay was rejected: Compose does not move a pointer stream between composables, and the hand-off would drop or duplicate events.

### 6. Reading mode is the renamed immersive mode

`ImmersiveMode`, `ImmersiveState` and `ImmersiveEvent` become `ReadingMode`, `ReadingState` and `ReadingEvent`, with the same states, events and transition table. The new behavior is layout only and follows from `ReadingState.reading`:

- **Compact header:** the title, then the feed and the date on one line in `labelMedium`; the author and the divider are left out.
- **Full-width images:** an image block extends over the `LazyColumn`'s side padding with a `layout` modifier that widens its constraints by both margins and offsets it. The text keeps its margins.

`ReaderSettings.immersive` becomes `readingMode` with `@SerialName("immersive")`, so the stored value carries over without a migration (entry-view "Update from immersive mode").

*Alternative:* a second, separate "reading mode" next to immersive mode. Two toggles that both hide the bars would confuse more than help. Rejected.

### 7. Text appearance in `:domain`

```text
  TextAppearance(size: TextSize, spacing: LineSpacing, width: TextWidth)
  TextSize     P75 P85 P100 P115 P130 P150 P175   percent; larger(), smaller() stop at the ends
  LineSpacing  COMPACT 1.40  NORMAL 1.65  RELAXED 1.90   line height / font size
  TextWidth    WIDE 16 dp  NORMAL 24 dp  NARROW 40 dp    side margin
```

`ReaderSettings` gains `text: TextAppearance = TextAppearance()`, so the defaults are today's look: 17 sp with 28 sp lines (1.65) and 24 dp margins. 16 dp is the app's `ScreenPadding` and keeps the text out of the back gesture areas. `:app` derives `ReaderTypography` from it (`sized(base × size, base × size × spacing)`; headings and code scale the same way) and replaces `ReadingPadding` with the chosen margin. The entry header scales with the text size too. Values that cannot be read fall back to the default (`coerceInputValues`).

The sheet is a Material 3 `ModalBottomSheet` with a size stepper (− and + buttons with the percent between them), and segmented buttons for spacing and width. Each change calls `settings.update`; the entry view collects `settings.text` and recomposes. The `LazyColumn` keeps its first visible item when the text is resized, so the paragraph being read stays on screen (reader-appearance "Changes apply at once").

### 8. Tracking pixels

`HtmlContentParser` drops an `img` whose `width` and `height` attributes are both present and parse to 1 or less. Only declared attributes count: the size of a loaded image is not known while parsing, and CSS sizes are not evaluated.

## Risks / Trade-offs

- [Decoding at original size uses more memory on image-heavy entries] → The 4096 px cap, and the cache is cleared when the entry view is left. A test checks the request size.
- [Gesture conflicts: the viewer's drag against the system back gesture at the screen edges] → The viewer hides the system bars with `BEHAVIOR_DEFAULT`, like reading mode (with transient-by-swipe the first edge swipe does not go back); the back gesture still closes the viewer, which is what the user expects there.
- [Full-width images in reading mode reach into the back gesture areas] → Images have no edge-swipe action of their own, and a tap opens the viewer; an edge swipe still goes back.
- [Renaming `ImmersiveMode` touches many files of phase 2] → A mechanical rename in one commit, before the behavior changes, with the existing tests renamed alongside.
- [Very long entries reflow slowly when the text size changes] → Only the visible items of the `LazyColumn` are laid out again.

## Migration Plan

No database change. The settings file gains a `text` object; a missing one means the defaults, and the `immersive` key keeps its name. A rollback to the phase 2 build ignores the `text` key (`ignoreUnknownKeys`) and reads `immersive` as before.

## Open Questions

- The maximum zoom is eight times the fitted size, which the user accepted as the start value. It is a constant in `ImageZoom`, tuned after use on the phone (task 8.3).
- The useful text size range. The steps 75 % to 175 % are a start; task 8.4 tries them on the phone, and steps that turn out not to be useful are removed before the change is archived.
- Whether "Text appearance" should also be reachable from the Settings screen. It can be added later without changing this design.
