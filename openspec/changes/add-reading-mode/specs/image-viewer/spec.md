# Spec Delta

## Purpose

Shows an image of an entry on its own, full screen, so that small, blurry or oversized comics can be enlarged, moved and read, with the image's caption and link at hand.

## ADDED Requirements

### Requirement: Opening the image viewer
Tapping a loaded image in the entry view SHALL open it in the image viewer, full screen on a dark background with the system bars hidden, in reading mode and outside it. Opening the viewer SHALL NOT change the entry's read or starred state. An image that is still loading or failed to load SHALL NOT open the viewer.

#### Scenario: Tap on a comic
- **WHEN** the user taps a loaded image in the entry view
- **THEN** the image viewer opens with that image, full screen on a dark background

#### Scenario: Tap on an image that failed
- **WHEN** the user taps the failure indicator of an image
- **THEN** the image viewer does not open and the entry view stays as it is

#### Scenario: Opening does not change the entry
- **WHEN** the user marks a read entry unread, then opens one of its images and closes the viewer
- **THEN** the entry is still unread, and its star is unchanged

### Requirement: Pinch in the entry view
A pinch with two fingers on a loaded image in the entry view SHALL zoom that image around the fingers while they stay down, without swiping the pager or scrolling the entry. When the fingers are lifted with the image larger than its size in the entry, the image viewer SHALL open at that zoom and position; otherwise the image SHALL return to its place in the entry.

#### Scenario: Pinch on a comic in the entry view
- **WHEN** the user spreads two fingers over a loaded image in the entry view and lifts them
- **THEN** the image grows under the fingers while they move, and the image viewer opens at the zoom and position they left it at

#### Scenario: Pinch that ends small
- **WHEN** the user pinches an image in the entry view and lifts the fingers with the image no larger than before
- **THEN** the image returns to its place in the entry and the viewer does not open

### Requirement: Fitted image
The image viewer SHALL first show the image whole, scaled up or down to the largest size that fits the screen while keeping its aspect ratio, and centered.

#### Scenario: Small comic
- **WHEN** the user opens an image that is smaller than the screen
- **THEN** it is enlarged until its width or height fills the screen, without distortion

#### Scenario: Tall comic
- **WHEN** the user opens an image that is taller than the screen
- **THEN** it is shrunk until its whole height fits the screen, centered horizontally

### Requirement: Pinch zoom
A pinch SHALL zoom the image around the point between the fingers, between the fitted size and eight times the fitted size; moving both fingers SHALL move the image at the same time.

#### Scenario: Zoom in on a panel
- **WHEN** the user spreads two fingers over a panel of the fitted image
- **THEN** the image grows and the panel stays under the fingers

#### Scenario: Zoom limits
- **WHEN** the user pinches beyond eight times the fitted size, or below the fitted size
- **THEN** the image stops at eight times the fitted size, or returns to the fitted size

### Requirement: Panning the zoomed image
While the image is larger than the fitted size, a drag with one finger SHALL move it. The image SHALL NOT be moved so far that empty space appears between its edge and the screen's edge, unless the image is smaller than the screen in that direction, in which case it stays centered in that direction.

#### Scenario: Drag across a zoomed comic
- **WHEN** the image is zoomed and the user drags it to the left
- **THEN** the image moves with the finger and stops when its right edge reaches the right edge of the screen

### Requirement: Double tap
A double tap on the fitted image SHALL zoom in at the tapped point, to the size at which the image fills the screen's width or to twice the fitted size, whichever is larger. A double tap on a zoomed image SHALL return it to the fitted size.

#### Scenario: Double tap a tall comic
- **WHEN** the user double-taps a fitted tall comic near its top
- **THEN** the comic fills the screen's width and its top part is shown

#### Scenario: Double tap to zoom out
- **WHEN** the image is zoomed and the user double-taps it
- **THEN** it returns to the fitted size

### Requirement: Caption
If the image has a title or, without one, an alt text, the image viewer SHALL show it as a caption at the bottom of the screen, over the image. A single tap SHALL hide or show the caption and the viewer's buttons together.

#### Scenario: xkcd title text
- **WHEN** the user opens an image whose title is "The joke"
- **THEN** "The joke" is shown as the caption

#### Scenario: Hide the controls
- **WHEN** the caption and buttons are shown and the user taps the image once
- **THEN** the caption and buttons are hidden, and the next single tap shows them again

### Requirement: Link of a linked image
If the image is inside a link in the content, the image viewer SHALL offer "Open link", which opens the link target in the browser.

#### Scenario: Comic linked to its page
- **WHEN** the user opens an image that the content wraps in a link to `https://comic.example.org/42`
- **THEN** the viewer offers "Open link", and choosing it opens `https://comic.example.org/42` in the browser

#### Scenario: Image without link
- **WHEN** the user opens an image that is not inside a link
- **THEN** the viewer offers no "Open link"

### Requirement: Paging through the entry's images
At the fitted size, a horizontal swipe in the image viewer SHALL show the entry's next or previous image, in the order of the content. A swipe SHALL NOT move the entry view to another entry. While the image is zoomed, a horizontal drag SHALL pan it instead.

#### Scenario: Multi-panel entry
- **WHEN** an entry has three images, the viewer shows the first one fitted, and the user swipes to the left
- **THEN** the viewer shows the second image, fitted

#### Scenario: Last image
- **WHEN** the viewer shows the entry's last image and the user swipes to the left
- **THEN** the viewer stays on the last image and the entry view stays on the same entry

### Requirement: Closing the image viewer
Back and the viewer's close button SHALL close the image viewer and return to the entry view at the same entry and scroll position, in the reading mode state it was in.

#### Scenario: Back from the viewer
- **WHEN** the user scrolled halfway down an entry, opened an image and presses Back
- **THEN** the entry view shows the same entry at the same scroll position

### Requirement: No second download
The image viewer SHALL show the image that the entry view has already loaded, at the resolution it was loaded in, without downloading it again while the entry view is open. It MUST NOT store the image on disk and MUST NOT load it over unencrypted HTTP.

#### Scenario: Viewer offline
- **WHEN** the device goes offline after an image was loaded in the entry view and the user opens it in the viewer
- **THEN** the viewer shows the image

#### Scenario: Zoomed comic stays sharp
- **WHEN** the image file is larger than the screen and the user zooms in to twice the fitted size
- **THEN** the viewer shows the image's own pixels at that size, not an enlarged screen-sized copy
