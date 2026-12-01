# 0138: Tap-zone layouts and the zones overlay

Status: accepted, 2026-11-30. Issue #475. Builds on [0069](0069-image-sources-and-the-reader.md), [0104](0104-reader-settings-per-work.md) and [0124](0124-books-and-the-epub-reader.md).

## Context
The reader of [0069](0069-image-sources-and-the-reader.md) had one layout of tap zones (the outer 30% of the width at each side), a switch that inverted it and one that turned it off. Readers coming from Kindle or Mihon expect their own layouts, and a user could not tell what a tap would do without trying it.

## Decision

### Layouts
- `TapZones` gains `L_SHAPED`, `KINDLE` and `LEFT_RIGHT` beside `EDGES`, `INVERTED` and `OFF`. The setting keeps its key (`reader.tapZones`, per work by [0104](0104-reader-settings-per-work.md)) and stores the enum name, so the three earlier values keep their meaning and nothing migrates.
- Paged, left to right: `L_SHAPED` turns back on the left third and the top third of the middle column and on on the right third and the bottom third of the middle column, with the middle for the bars. `KINDLE` shows the bars on the top 15%, goes back on the left 20% below it and on everywhere else. `LEFT_RIGHT` goes back on the left 40%, on on the right 40% and shows the bars in the strip between.
- Right to left mirrors every layout about the vertical axis, as the edge zones already did.
- A column (vertical mode, and a book in scrolled flow) has one axis: every layout but `OFF` and `INVERTED` scrolls on its top and bottom thirds, as before. A book in paged flow uses the paged geometry; no layout is withheld from books.
- The geometry is `tapRegions(zones, mode)`, a list of rectangles that covers the page exactly once; `tapAction` looks a tap up in it and the overlay draws it, so what is shown cannot differ from what a tap does.

### The overlay
- It draws each region over a scrim with its action in words (previous page, next page, show the bars), in the secondary, primary and variant container colours, so colour is not the only cue. A tap anywhere or Back closes it. It fades in and out, and does not animate when the app or the system reduces motion.
- It shows the first time a reader (comic or book) opens on a device and zones are not off: `device.reader.tapZonesSeen` (unlike the per-work values of [0104](0104-reader-settings-per-work.md) it is `device.`, so backups and sync skip it) is set once the overlay is on screen, not when it is dismissed, so Back does not bring it again, and not when the reader opens, so a chapter that fails to load does not use it up.
- The reader sheet's Reading tab has a "Show tap zones" action under the layout choice; it closes the sheet and shows the overlay for the layout in force.
