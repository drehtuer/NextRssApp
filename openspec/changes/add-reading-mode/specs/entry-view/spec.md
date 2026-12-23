# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: Immersive reading mode`
- TO: `### Requirement: Reading mode`

## MODIFIED Requirements

### Requirement: Reading mode
The entry view SHALL offer a reading mode that hides the app bar, its actions and the system bars, shows the header as the title and one line with the feed and date, and lets images span the full screen width. While it is on, a single tap on the content outside links and images SHALL show the app bar and system bars until the next tap or scroll. The text SHALL keep its side margins.

#### Scenario: Turn immersive mode on
- **WHEN** the user turns on reading mode
- **THEN** the app bar and the system bars are hidden, the header shows the title and one line with the feed and date, and images span the full screen width

#### Scenario: Show the controls
- **WHEN** reading mode is on and the user taps the content outside a link or image
- **THEN** the app bar and the system bars are shown

#### Scenario: Turn immersive mode off
- **WHEN** the user turns off reading mode
- **THEN** the app bar and the system bars stay visible, and the full header and the image margins return

#### Scenario: Tap on an image in reading mode
- **WHEN** reading mode is on and the user taps a loaded image
- **THEN** the image opens in the image viewer and the controls stay hidden

### Requirement: Remembered reading mode
The app SHALL remember whether reading mode is on, for every entry and across app restarts, until the user turns it off. An immersive mode that was on before this change SHALL be on as reading mode.

#### Scenario: Next entry in immersive mode
- **WHEN** reading mode is on and the user swipes to the next entry
- **THEN** the next entry is shown in reading mode

#### Scenario: App restarted
- **WHEN** reading mode was on and the user restarts the app and opens an entry
- **THEN** the entry is shown in reading mode

#### Scenario: Update from immersive mode
- **WHEN** immersive mode was on and the app is updated to the version with reading mode
- **THEN** entries open in reading mode

### Requirement: Links open outside the app
Tapping a link in the content SHALL open the link target in the browser. Tapping an image inside a link SHALL open the image viewer, which offers the link (image-viewer "Link of a linked image").

#### Scenario: Tap on link
- **WHEN** the user taps a link in the content
- **THEN** the link opens in the browser

#### Scenario: Tap on a linked image
- **WHEN** the user taps a loaded image that the content wraps in a link
- **THEN** the image viewer opens with the image and offers "Open link"

### Requirement: Scrollable content
The entry view SHALL scroll vertically to show content longer than the screen, and SHALL keep a margin on both sides of the screen so that text does not reach into the system's edge gesture areas. In reading mode, images SHALL span the full screen width.

#### Scenario: Long entry
- **WHEN** the content is longer than the screen
- **THEN** the user can scroll through all of it

#### Scenario: Comic in reading mode
- **WHEN** reading mode is on and the entry contains an image
- **THEN** the image spans the full screen width while the text keeps its margins

### Requirement: Native content rendering
The entry view SHALL render the entry's HTML content natively as formatted text and images, without an embedded web browser. Paragraphs, headings, emphasis, lists, block quotes and links SHALL be preserved; scripts, styles, unsupported elements and tracking pixels (images that declare a width and a height of 1 pixel or less) SHALL be dropped.

#### Scenario: Formatted text
- **WHEN** the content contains paragraphs, bold text and a list
- **THEN** they are shown with paragraph breaks, emphasis and list formatting

#### Scenario: Script in content
- **WHEN** the content contains a script element
- **THEN** the script is not executed and not shown

#### Scenario: Tracking pixel
- **WHEN** the content ends with an image declared as `width="1" height="1"`
- **THEN** that image is not shown and leaves no placeholder or gap
