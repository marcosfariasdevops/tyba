---
id: 003.1
title: Branded thumbnails on bookmark pages, the player side panel and the parts panel
wave: 003
depends_on: [002.1]
---

## Goal
Issue #214 gap 2 (grill Q5). Where bookmark pages, the player side panel and the parts panel show an item's own thumbnail, they use the same candidates as cards: DeArrow first, the original as fallback, stored sizes, retry. Chapter, part and entry stills of their own stay as they are. This last wave also runs the full gate.

## Scope
In: `BookmarkPages.kt` (`BookmarkItemCard`, `BookmarkItemPage` header), `player/SidePanel.kt` (chapter row fallback), `player/PartsPanel.kt` (entry and part row fallbacks).
Not in: `Thumbnail`/candidates logic (002.1), core.

## Files
- `ui/src/commonMain/kotlin/BookmarkPages.kt`
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/PartsPanel.kt`
- `ui/src/jvmTest/kotlin/BookmarkPanesTest.kt` (extend if it already renders the pages; otherwise a new `BrandedPanelsTest.kt`)

## Steps
Context: after 002.1 there is `Thumbnail(candidates: List<String>, type, modifier, ..., itemSource, decorative)` and `@Composable rememberThumbnailCandidates(item: PlayItem): List<String>` (in `Branding.kt`). Today:
- `BookmarkPages.kt:181` and `:231` call `Thumbnail(g.item.thumbnail, ...)`;
- `SidePanel.kt:236` calls `Thumbnail(c.thumbnail ?: fallbackThumbnail, ...)`, where `fallbackThumbnail` is the item's;
- `PartsPanel.kt:79` calls `Thumbnail(e.thumbnail ?: n.item.thumbnail, ...)` and `:121` calls `Thumbnail(p.thumbnail ?: n.item.thumbnail, ...)`.

Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. `BookmarkPages.kt`: both calls pass `rememberThumbnailCandidates(g.item)` and `itemSource = g.item.source`. Keep the existing modifiers and click handlers.
2. `PartsPanel.kt`: compute `val itemThumbs = rememberThumbnailCandidates(n.item)` once per list, outside the lazy items. Each row passes `e.thumbnail?.let(::listOf) ?: itemThumbs` (and `p.thumbnail?.let(::listOf) ?: itemThumbs`) with `itemSource = n.item.source`. An entry's or part's own still is never replaced by DeArrow.
3. `SidePanel.kt`: wherever `fallbackThumbnail` comes from the playing item, pass the item's candidates down (a `List<String>` parameter replacing or next to `fallbackThumbnail`, computed with `rememberThumbnailCandidates(n.item)` where the panel is built). The row uses `c.thumbnail?.let(::listOf) ?: fallbackCandidates`. Update the `SidePanel(...)` call in `PlayerScreen.kt:422` only if the signature must change. That one-line change is allowed because 001.1 is merged by now.
4. Test:
   - the bookmark item page with a `BookmarkGroup` whose item has `thumbnails` renders, with `LocalBranding` null (no DeArrow), and the semantics tree still holds the "Play" action;
   - a unit check (or a compose test) that the parts list with a part lacking its own thumbnail uses the item's candidates.
   Reuse the fixtures in `BookmarkPanesTest.kt`/`PartsTest.kt`.
5. Run the full gate: `sh scripts/check.sh`. Fix anything this batch broke.
6. End the commit message with `Closes #214`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*BookmarkPanesTest*' --tests '*PartsTest*' --tests '*PlayerPanesTest*' --tests '*SidePaneTest*'
sh scripts/check.sh
```

## Risks
- `rememberThumbnailCandidates` inside lazy item lambdas would start one branding lookup per row. Compute it once outside the list (steps 2 and 3).
- The side panel's chapter stills come from the source. Only the fallback becomes branded, per grill Q5 ("not chapter/part stills of their own").
