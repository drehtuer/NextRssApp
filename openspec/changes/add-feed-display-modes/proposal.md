# Proposal

## Why

Some webcomic feeds do not carry the comic. Penny Arcade's items say only `New Comic: <title>`, and Oglaf's show a title card and a banner while the strip is only on the web page. Today the user has to open the browser for every such entry. This is the "per-feed display modes including page scraping" of roadmap phase 4: for a feed the user chooses, the app takes the comic from the entry's web page and shows it in the entry view, where `add-reading-mode`'s image viewer can zoom it.

## What Changes

- **Display mode per feed:** every feed has a display mode. "Feed content" is today's behaviour and the default. "Image from page" fetches the entry's web page when the entry is shown and displays the images that a CSS selector picks from it, in place of the images of the feed content. The feed's text stays.
- **Selector:** "Image from page" takes a CSS selector, for example `#comic img`. Without a selector, the app takes the page's `og:image`. The selector applies to `img` elements and to elements with a `src`; other matches are ignored.
- **Feed settings:** a new "Feeds" screen, reachable from Settings and from a long press on a feed in the entry list's drawer, lists the feeds. A feed's screen sets its display mode and selector, and "Try it" fetches the feed's newest entry and shows what the mode finds, before the user saves.
- **Page fetching:** pages are fetched over HTTPS only, without Nextcloud credentials or cookies, with a size and time limit, and are not stored on disk. A page that cannot be fetched, or in which the selector finds nothing, shows the feed content with a notice and a link to the page.
- **Housekeeping:** the setting of a feed that is removed in Nextcloud is dropped at the next sync.
- **Survey first:** before implementation, the webcomic survey of the MVP's follow-up is run against the user's instance. It lists the feeds whose items lack the image, and the selector each one needs. Its result goes into the tests as fixtures and into `doc/` as a table of known selectors. The fixtures are not pushed, because the repository is public.

### Out of scope

- **Full article from the page** ("reader view" for text feeds). The user noted that self-hosted full-text proxies already do this and that Nextcloud News can subscribe to their feeds, so it is not planned here. The mode list leaves room for an "Article from page" mode in a later change.
- **Syncing the feed settings through Nextcloud** (a config file in the user's Nextcloud files, as the roadmap planned). This change stores them on the device, like the other reader settings. Syncing them is planned for a later phase and can be added without changing the modes.
- **The alt-text option** of the phase 4 plan: `add-reading-mode`'s image viewer shows the title or alt text as its caption, which covers it.
- Built-in selectors that the app applies without the user choosing them, and running scripts of the page: pages whose comic is only drawn by JavaScript cannot be supported.
- Caching pages or images for offline reading: roadmap phase 3.

## Capabilities

### New Capabilities

- `feed-display`: how the entries of a feed are displayed: the display modes, the selector, fetching the entry's page and its failure cases, the feed settings screen and its trial, and the cleanup of removed feeds.

### Modified Capabilities

- `app-settings`: the settings screen gains a "Feeds" entry that opens the feed settings.

## Impact

- `:domain`: `FeedDisplay` (mode, selector) per feed id in `ReaderSettings`; a `PageImages` extractor (jsoup, already a dependency of `:domain`) that applies the selector or `og:image` and resolves relative URLs; a `PageFetcher` interface with a fake in `testFixtures`; `LoadEntry` combines the feed content and the page images by the feed's mode; the cleanup of removed feeds next to `resolveLists()`.
- `:app`: an OkHttp `PageFetcher` without the Nextcloud authenticator, HTTPS-only, with a body limit; the feed settings screens and routes; a long press in the drawer; the notice in the entry view.
- `:data`: the `feedDisplay` map in the settings JSON.
- Network: new requests to the hosts of the feeds' entry links, only for feeds the user switched to "Image from page", and only when such an entry is shown.
- Docs: `doc/architecture.adoc` (the content pipeline with the page step, screens), `doc/android.adoc` (the page fetcher, feed settings), and a table of the survey's known selectors.
- Depends on `add-reading-mode` only in that the page images open in its image viewer; it can be implemented after it.
