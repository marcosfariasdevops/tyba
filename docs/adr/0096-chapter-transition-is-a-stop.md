# 0096: The chapter transition is a stop

Status: accepted, 2026-11-27. Issue #253. Amends [0069](0069-image-sources-and-the-reader.md).

## Context
The transition page ("Finished X / Next: Y") flashed by: the next chapter opened as soon as its first image was preloaded. A late page size could also re-pair the spreads and move the end page under the reader, pulling them back onto the last screen. In the paged modes nothing was drawn until a page image loaded, so a pending page looked empty.

## Decision
- **The end transition page is a stop.** Landing on it opens nothing. One more forward turn of any kind (swipe, edge tap, key, wheel, or scrolling a screen past the footer in the vertical mode) or the Read next button opens the next chapter.
- **With chapters missing in between**, only Read next opens it, so the warning is seen.
- **A re-pair keeps the end page**: while the reader is on it, a change of the screens leaves them on it.
- **Going back opens the end**: a turn back past the first page of a chapter, or the previous chapter button, opens the previous chapter on its last screen (a split wide page's second half, the last spread), as a reader going backwards expects, whatever its history says. Opening a chapter from a list or a bookmark keeps where it was left.
- **Loading state**: each paged page, and each slot of a spread, shows a portrait box on surfaceContainer with a loading indicator until its image loads. Errors keep the per-slot Retry.

## Consequences
One extra turn per chapter. The paged reader holds one more pager page past the end page, and the column one more item after the footer, only while a turn may open the next chapter.
