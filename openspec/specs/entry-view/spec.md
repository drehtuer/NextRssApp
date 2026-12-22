# entry-view Specification

## Purpose

Displays a single entry in full — its title, metadata and content with images — and marks it read when the user opens it.

## Requirements

### Requirement: Entry header
The entry view SHALL show the entry title, the feed title, and the publish date and time in the device's locale and time zone. If the entry has an author, the view SHALL show it.

#### Scenario: Header with author
- **WHEN** the user opens an entry with title, feed, publish date and author
- **THEN** all four are shown above the content

#### Scenario: Header without author
- **WHEN** the entry has no author
- **THEN** the header shows title, feed and date without an empty author field

### Requirement: Native content rendering
The entry view SHALL render the entry's HTML content natively as formatted text and images, without an embedded web browser. Paragraphs, headings, emphasis, lists, block quotes and links SHALL be preserved; scripts, styles and unsupported elements SHALL be dropped.

#### Scenario: Formatted text
- **WHEN** the content contains paragraphs, bold text and a list
- **THEN** they are shown with paragraph breaks, emphasis and list formatting

#### Scenario: Script in content
- **WHEN** the content contains a script element
- **THEN** the script is not executed and not shown

### Requirement: Links open outside the app
Tapping a link in the content SHALL open the link target in the browser.

#### Scenario: Tap on link
- **WHEN** the user taps a link in the content
- **THEN** the link opens in the browser

### Requirement: Inline images
Images in the content SHALL be shown at their position in the text, scaled to fit the screen width while keeping their aspect ratio. While an image loads, a placeholder SHALL be shown; if loading fails, a failure indicator SHALL replace it without breaking the rest of the content.

#### Scenario: Image loads
- **WHEN** an entry with an image is opened with connectivity
- **THEN** the image appears in place, fitted to the screen width

#### Scenario: Image fails to load
- **WHEN** an image cannot be loaded
- **THEN** a failure indicator is shown in its place and the rest of the entry remains readable

### Requirement: Image attachments
If an entry has an image attachment (enclosure) that does not already appear in the content, the entry view SHALL show it with the content. Attachments of other types SHALL be shown as a link that opens in the browser.

#### Scenario: Image enclosure
- **WHEN** an entry has an image enclosure not present in its content
- **THEN** the enclosure image is shown with the content

#### Scenario: Audio enclosure
- **WHEN** an entry has an audio enclosure
- **THEN** a link to the attachment is shown

### Requirement: Live image loading
Images and attachments SHALL be loaded from the network each time the entry is shown. The app MUST NOT store them on disk.

#### Scenario: Reopening an entry
- **WHEN** the user opens an entry, leaves it, and opens it again
- **THEN** its images are loaded from the network again

#### Scenario: Offline entry view
- **WHEN** the user opens an entry without connectivity
- **THEN** the text content is shown and images show the failure indicator

### Requirement: HTTPS-only image loading
Images and attachments SHALL be loaded over HTTPS only. An image URL using `http://` SHALL be requested via `https://` instead; if that fails, the failure indicator SHALL be shown. The app MUST NOT load content over unencrypted HTTP.

#### Scenario: HTTP image URL
- **WHEN** the content references `http://example.org/comic.png`
- **THEN** the app requests `https://example.org/comic.png` and shows the image if that succeeds, or the failure indicator otherwise

### Requirement: Mark read on open
Opening an unread entry SHALL mark it read as defined by feed-sync. The entry SHALL stay open and readable after being marked read.

#### Scenario: Opening an unread entry
- **WHEN** the user opens an unread entry
- **THEN** the entry is marked read and remains displayed until the user leaves it

### Requirement: Scrollable content
The entry view SHALL scroll vertically to show content longer than the screen, and SHALL keep a margin on both sides of the screen so that content does not reach into the system's edge gesture areas.

#### Scenario: Long entry
- **WHEN** the content is longer than the screen
- **THEN** the user can scroll through all of it
