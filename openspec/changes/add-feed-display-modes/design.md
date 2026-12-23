# Design

## Context

- **Content pipeline.** `LoadEntry` turns an entry into `OpenedEntry(entry, blocks)`: `EntryContent.blocks(body, url, enclosureMime, enclosureLink)` runs `HtmlContentParser` (jsoup, in `:domain`) and adds the enclosure. Blocks are computed when a page of the entry pager is composed, not stored. `ContentUrls` already rewrites `http://` image URLs to `https://`. The MVP design planned that "phase 4's scrape mode produces [`Image` blocks] from a fetched page instead of the item body".
- **Settings.** `ReaderSettings` is JSON in DataStore (`ignoreUnknownKeys`); `resolveLists()` runs after each sync and replaces lists whose folder or feed vanished.
- **HTTP.** `:nextcloud` owns the Nextcloud client with its authenticator. Coil has its own OkHttp client for images, without credentials, and no disk cache.
- **Images.** After `add-reading-mode`, every `ContentBlock.Image` can be opened in the image viewer.

The survey of the user's webcomic feeds has not been run yet; the selectors named here are examples, not findings.

## Goals / Non-Goals

**Goals:**

- The decision which blocks an entry shows, and the extraction from a page, are pure `:domain` code, tested against saved pages.
- A feed the user did not configure costs nothing: no request, no delay.
- The comic's site learns nothing from the app except the request for the public page.

**Non-Goals:**

- A general reader view or article extraction.
- Background prefetching of pages; it belongs with the offline work of phase 3.

## Decisions

### 1. Page scraping is its own change, after `add-reading-mode`

The reading mode helps every entry with images, needs no new network access and was the user's main complaint; scraping needs the survey first, adds requests to third-party sites and a settings screen. Keeping them apart lets the reading mode ship without waiting for the survey. This change is phase 4 of the roadmap, without the config sync (see proposal, Out of scope).

### 2. Modes as data in `:domain`

```text
  FeedDisplay(mode: DisplayMode = FEED_CONTENT, selector: String? = null)
  DisplayMode  FEED_CONTENT | PAGE_IMAGE        (room for PAGE_ARTICLE later)
  ReaderSettings.feedDisplay: Map<Long, FeedDisplay>   feed id -> setting; absent = default
```

An unknown mode in the stored JSON reads as `FEED_CONTENT` (`coerceInputValues`). `dropRemovedFeeds(feeds)` runs after sync next to `resolveLists()` and keeps only ids of feeds that still exist; it is skipped when the sync failed, so a failed request never wipes the settings.

### 3. Extraction: `PageImages`

`PageImages.extract(html, pageUrl, selector)` parses with jsoup and returns `ContentBlock.Image`s:

- with a selector: `doc.select(selector)`; each match that is an `img` or has `src` yields itself, any other match yields its descendant `img`s; duplicates by URL are removed, page order kept;
- without one: `meta[property=og:image]`;
- `src` falls back to `srcset`'s largest candidate when `src` is missing or a data URL; URLs are resolved against `pageUrl` and pass through `ContentUrls` (HTTPS only); `alt` and `title` are kept, so the viewer's caption works;
- an invalid selector (jsoup `Selector.SelectorParseException`) is a result of its own, `InvalidSelector`, so the settings screen can say so.

It returns `Found(images)`, `NothingFound` or `InvalidSelector`. Tests run against pages saved during the survey (kept local, see proposal) and against small hand-written pages that go into the repository.

### 4. Fetching: `PageFetcher`

A `:domain` interface, `suspend fun fetch(url: String): PageResult` (`Html(text, finalUrl)` or `Failed(reason)`), with a scripted fake in `testFixtures`. The `:app` implementation uses a separate OkHttp client:

- no authenticator, no cookie jar, the app's own `User-Agent` without user data;
- the URL is upgraded to HTTPS by `ContentUrls` first; redirects are followed only to `https://` (OkHttp's `followSslRedirects(false)` plus a check of the final URL);
- the body is read up to 5 MiB, the call times out after 20 s, `Content-Type` must be `text/html` or `application/xhtml+xml`;
- the charset comes from the header, else jsoup's detection.

*Alternative:* reuse Coil's client. It has an image-specific configuration and its own lifecycle; a small dedicated client keeps the limits explicit. Rejected.

### 5. Combining in `LoadEntry`

`OpenedEntry` gains `page: PageState` (`NotUsed`, `Loading`, `Found`, `Failed(link)`). For `PAGE_IMAGE` with a link, `LoadEntry` emits the feed content without its images and `Loading` at once, so the text appears immediately, then fetches and emits either the page images appended after the text (`Found`) or the full feed content with `Failed(link)`. Without a link it behaves like `FEED_CONTENT`. The entry view shows a placeholder for `Loading` and the notice for `Failed`. Read marking is unchanged: it happens when the page settles, independently of the fetch.

The pager composes only the current page (`beyondViewportPageCount = 0`), so pages are fetched one entry at a time, only for entries the user actually looks at.

### 6. Feed settings screens

Two routes: `FeedsRoute` (the feeds grouped by folder from `sourceTree`, each with its mode) and `FeedDisplayRoute(feedId)`. The feed screen has the mode as segmented buttons, the selector field, "Try it" and "Save". "Try it" runs the same `LoadEntry` combination on the feed's newest entry with a link, with the unsaved `FeedDisplay`, and shows the found images as thumbnails or the failure text. The drawer's feed rows get a long-press handler that navigates to `FeedDisplayRoute`.

## Risks / Trade-offs

- [Sites change their markup and the selector breaks] → The entry falls back to the feed content with a notice and a link to the page, and "Try it" makes fixing the selector quick.
- [Sites block or rate-limit unknown clients] → One request per opened entry, no prefetch; a block shows the notice.
- [Comics drawn by JavaScript] → Not supported; the survey shows which feeds are affected, and they stay on "Feed content".
- [Privacy: the comic's site sees the user's IP and when they read] → The same as opening the page in the browser, and only for feeds the user switched on; no credentials or cookies are sent.
- [Large pages slow the entry view] → The text shows first, the 5 MiB and 20 s limits bound the rest.

## Migration Plan

No database change. The settings JSON gains `feedDisplay`; a missing key means every feed shows its content. A rollback ignores the key.

## Open Questions

- The exact selectors for Penny Arcade, Oglaf and the other feeds the survey finds; they go into the documentation table and the fixture tests, not into the app.
