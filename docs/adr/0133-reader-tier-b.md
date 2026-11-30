# 0133: Reader features of Tier B

Status: accepted, 2026-11-30. Issue #307. Builds on [0069](0069-image-sources-and-the-reader.md) and [0104](0104-reader-settings-per-work.md).

## Context
The reader of [0069](0069-image-sources-and-the-reader.md) left seven features of the Mihon comparison for later. They change what a page shows and what the reader offers around it, and a few of them need the platform (the clipboard, the share sheet, the system bars). None contradicts 0069; this records the choices they needed.

## Decision

### Wide pages on a narrow window: split in two halves
- A page wider than tall (a double-page scan) on a window that is not wider than it is tall is read as two screens, its two halves, one after the other. Reading order decides which half comes first (the left one, the right one in right to left). It reads like a normal page and reuses the request that decodes a part of an image.
- It applies in the paged modes when the window shows one page per screen. A window that shows spreads, or one wider than tall, draws the wide page whole, as before. Setting "Split wide pages", on by default.
- `readerLayout` gains the split as a second list beside the screens (which half each screen is, 0 for a whole page). A split page is found at its first half; the page counts as seen once its second half shows. The pure geometry (`halfOf`, `regionOf`) and the layout have unit tests.

### Crop borders
- Setting "Crop borders", off by default, in the paged modes and the vertical one; its hint says a strip only loses its sides. `detectBorders` (a pure function with unit tests) takes the margin colour the corners share and trims each edge while its lines are all that colour, within a tolerance and allowing 2% of specks. A page whose corners disagree, or that is blank, stays whole; no more than 45% of an axis is taken.
- It runs inside the Coil transformation that already cuts the page (`regionRequest`) over a pixel reader per platform (Skia `Bitmap.getColor` on the desktop, `Bitmap.getPixel` on Android), reading a sample of each line. The request reports the sizes it saw, so a page whose size the source did not give is laid out from the file, and a spread weighs its pages by what is left of them.
- A strip in the vertical column loses only its sides: the same margins for every slice of it, found on the whole strip before it is cut. Its top and bottom run into the next slice or page.

### Page actions: a platform interface
- Right click (desktop) or long press (touch) on a page opens a menu with Save, Share and Copy. `PageActions` is provided by the app module like `PlayerPlatform`'s window and screenshots (`PlayerPlatform.pageActions`, none by default), and each action says whether the platform has it: the desktop saves to ~/Pictures/tyba and copies to the clipboard, with no share sheet; Android saves to Pictures/tyba through MediaStore and shares and copies a content URI of the cache through the FileProvider the crash reports already use.
- The reader hands the platform the page as PNG, decoded at its own size, never what is drawn: a cropped or halved page is saved whole.
- The gesture watches the pointer in the initial pass without consuming it, so it does not take part in zoom, pan or swipe; a right click is consumed so it does not also toggle the bars.

### Colour, dim and fullscreen
- "Grayscale" and "Invert colors" are one `ColorFilter` matrix on each page image (`pageColorMatrix`, unit tested); the reading surface and the transition pages keep their colours. "Dim" is a black layer over the pages (off, low, medium, high), apart from the screen brightness, which stays with Levels ([0044](0044-player-gesture-levels.md)) for a later issue.
- Fullscreen is a setting and a top bar button (F11 on the desktop). `WindowMode.setImmersive` is the player's fullscreen unless the platform has a gentler one: Android hides the system bars and leaves the orientation alone, which the player's fullscreen would lock to landscape.

### Chapter bookmark and tracking
- A bookmark button in the top bar adds or removes the bookmark on the current page. A bookmark of a comic chapter holds its page index in `positionMillis`, as its history row does, and shows as "Page 7" where a video shows a time; opening it opens the chapter at that page (`PlayerUi.readingStartPage`); a comic's bookmark timeline marks pages and the toggle removes only the bookmarks of the current page. A book has no spot to save yet and stays refused.
- Tracking needed no hook: finishing a chapter writes its history row, and every history write already goes through `trackAfterHistory`, which adds the work, counts finished entries and completes an ended series, as it does for an episode. A test pins it for chapters.

### Settings
All of them follow the reader settings pattern of [0104](0104-reader-settings-per-work.md): per work from the sheet, a default in Settings > Reader.

## Alternatives
- **Rotate a wide page to fit.** Simpler (a `graphicsLayer`), but the user turns the device or the head, and a spread scan is still small.
- **Scan on a second pass after the page loaded.** It needs a second request and shows the uncropped page first; the transformation sees the decoded bitmap anyway.
- **Share and copy the drawn page.** It would need a screenshot of the composition; the file is what the user means.
