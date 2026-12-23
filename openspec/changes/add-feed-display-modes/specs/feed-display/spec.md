# Spec Delta

## Purpose

Lets the user choose, per feed, whether an entry is shown from the feed's content or with the images taken from the entry's web page, so that webcomics whose feed lacks the comic can be read in the app.

## ADDED Requirements

### Requirement: Display mode per feed
Every feed SHALL have a display mode, "Feed content" or "Image from page". A feed the user has not configured SHALL use "Feed content", which shows the entry as the entry-view requirements define without fetching anything else.

#### Scenario: New feed
- **WHEN** a feed is added in Nextcloud and its first entry is opened in the app
- **THEN** the entry is shown from the feed's content and no web page is fetched

### Requirement: Image from page
In "Image from page", the entry view SHALL fetch the entry's web page when the entry is shown and SHALL show the images the selector finds there, in page order, in place of the images of the feed content. The text of the feed content SHALL stay. The page images SHALL open in the image viewer like other images.

#### Scenario: Penny Arcade comic
- **WHEN** a feed's mode is "Image from page" with a selector that matches the comic, and the user opens an entry whose content is only `New Comic: <title>`
- **THEN** the entry view shows the text and the comic's images from the page

#### Scenario: Oglaf strip
- **WHEN** a feed's mode is "Image from page" and its content shows a title card and a banner
- **THEN** the entry view shows the strip from the page instead of the title card and the banner

### Requirement: Selector
"Image from page" SHALL take an optional CSS selector. The images SHALL be the matching elements that are `img` elements or have a `src`, and the `img` elements inside other matching elements. Without a selector, the image SHALL be the page's `og:image`. Relative URLs SHALL be resolved against the page's address.

#### Scenario: Selector matches a container
- **WHEN** the selector is `#comic` and that element holds two `img` elements
- **THEN** both images are shown, in page order

#### Scenario: No selector
- **WHEN** the selector is empty and the page declares `og:image`
- **THEN** that image is shown

### Requirement: HTTPS-only page fetching
Pages SHALL be fetched over HTTPS only. A link using `http://` SHALL be requested via `https://`. The request MUST NOT carry the Nextcloud credentials or cookies, and the page MUST NOT be stored on disk. Images taken from a page SHALL be loaded like other images, over HTTPS only.

#### Scenario: HTTP entry link
- **WHEN** the entry's link is `http://comic.example.org/42`
- **THEN** the app requests `https://comic.example.org/42`, and shows the failure notice if that fails

#### Scenario: No credentials to the comic's site
- **WHEN** the app fetches an entry's page
- **THEN** the request carries no Authorization header and no cookie

### Requirement: Page failures
If the page cannot be fetched, is larger than 5 MiB, takes longer than 20 seconds, is not HTML, or the selector finds no image, the entry view SHALL show the feed content and a notice that the page's image could not be found, with a link that opens the page in the browser. The entry SHALL stay readable and be marked read as usual.

#### Scenario: Offline
- **WHEN** the device is offline and the user opens an entry of a feed in "Image from page"
- **THEN** the feed content is shown with the notice and the link to the page

#### Scenario: Selector finds nothing
- **WHEN** the site changed its layout and the selector matches no image
- **THEN** the feed content is shown with the notice and the link to the page

#### Scenario: Entry without link
- **WHEN** an entry of a feed in "Image from page" has no link
- **THEN** the feed content is shown without the notice and nothing is fetched

### Requirement: Feed settings
The feed settings SHALL list every feed with its display mode, grouped by folder as in the drawer. They SHALL be reachable from the settings screen and from a long press on a feed in the entry list's drawer. A feed's settings SHALL set its mode and, for "Image from page", its selector.

#### Scenario: From the drawer
- **WHEN** the user long-presses Penny Arcade in the drawer
- **THEN** the settings of the Penny Arcade feed open

#### Scenario: Change the mode
- **WHEN** the user sets a feed to "Image from page" with a selector and saves
- **THEN** the feed list shows it as "Image from page", and its entries are shown with the page images from then on

### Requirement: Trying a mode
A feed's settings SHALL offer "Try it", which applies the chosen mode and selector to the feed's newest stored entry with a link and shows the images found, or the failure, without saving.

#### Scenario: Selector works
- **WHEN** the user enters a selector and chooses "Try it"
- **THEN** the images it finds on the newest entry's page are shown, and nothing is saved until the user saves

#### Scenario: Selector fails
- **WHEN** the selector finds no image on the newest entry's page
- **THEN** "Try it" says that no image was found

### Requirement: Remembered feed settings
The app SHALL remember each feed's display mode and selector across app restarts. Logout SHALL keep them. When a sync shows that a feed was removed in Nextcloud, its settings SHALL be dropped.

#### Scenario: App restarted
- **WHEN** a feed is in "Image from page" and the user restarts the app
- **THEN** the feed is still in "Image from page" with the same selector

#### Scenario: Feed removed
- **WHEN** the user removes a configured feed in Nextcloud and the app syncs
- **THEN** the feed's settings are dropped
