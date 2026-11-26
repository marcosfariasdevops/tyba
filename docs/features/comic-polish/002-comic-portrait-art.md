---
id: 002.1
title: Comic portrait art - loading skeletons and History
wave: 002
depends_on: [001.1, 001.3]
---

## Goal
Comics keep their 2:3 portrait shape from the first frame: (a) loading skeletons on every comic list/grid (Browse comic shelves and section pages, Browse results scoped to comics, a series' chapters/volume lists, the Library's comic views) are portrait, so nothing changes shape when covers arrive; (b) History shows a comic entry with its portrait cover (card and list row) while videos stay 16:9 (grill Q2).

## Scope
In: the skeleton composables and `loadingSkeletons`/`moreSkeletons` (a `portrait` flag), the comic call sites, `MediaRow`/`MediaEntry` portrait thumbnails for rows, History passing `portrait` for comics, tests.
Not in: the item menu (001.1, merged), the volume shelf outline/menu (001.3, merged), mixed lists' skeletons (History, Feed, Downloads load before the types are known: they keep 16:9 skeletons).

## Files
- `ui/src/commonMain/kotlin/Components.kt` (`ThumbnailSkeleton`, `SkeletonRow`, `SkeletonCard`)
- `ui/src/commonMain/kotlin/Media.kt` (`loadingSkeletons`, `moreSkeletons`, `MediaRow` thumbnail, `MediaEntry`)
- `ui/src/commonMain/kotlin/BrowsePages.kt`
- `ui/src/commonMain/kotlin/BrowseResults.kt`
- `ui/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `ui/src/commonMain/kotlin/ComicVolumes.kt` (only the `loadingSkeletons` calls)
- `ui/src/commonMain/kotlin/HistorySection.kt`
- `ui/src/jvmTest/kotlin/ComicPortraitTest.kt` (new)
- `ui/src/commonMain/kotlin/CoverViewer.kt` (`onChange` nullable)

## Steps
Context: read `AGENTS.md` and `docs/features/comic-polish/grill.md`. Package `io.gitlab.marcosfariasdev.tyba.ui` (ui) / `io.gitlab.marcosfariasdev.tyba.core.library` (core), Material 3, explicit API mode in core. Comments follow the repo style (`// why:` lines, KDoc on non-obvious internals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not touch files owned by the other plans of this batch (listed under Risks).

Reading list: `Components.kt` ~lines 350-402 (`SkeletonBlock`, `ThumbnailSkeleton` with its hard-coded `aspectRatio(16f / 9f)`, `SkeletonRow`, `SkeletonCard`), `Media.kt` (`Thumbnail(..., aspect)`, `MediaCard` `portrait` -> `PORTRAIT_ASPECT` ~line 737, `MediaRow` thumb ~line 796, `MediaEntry` ~line 930 whose KDoc says rows keep their thumbnail, `GridLayout`, `loadingSkeletons` ~line 897), `BrowsePages.kt` lines ~160 and ~201 (`section?.type == ContentType.COMIC`), `BrowseResults.kt` ~66 and ~108, `BrowseCatalogUi.kt` ~211-224 (shelf cards: `portrait = type == ContentType.COMIC`, the skeleton cards at line 222), `ComicVolumes.kt` lines ~137 and ~262, `SeriesScreen.kt` (series chapter list skeletons if any), `LibraryScreen.kt` (~206, a comic-only scope if one exists), `HistorySection.kt` (~112 and the `MediaEntry` call).

1. `Components.kt`: `ThumbnailSkeleton(modifier, shape, aspect: Float = 16f / 9f)`; `SkeletonRow(thumbnail, large, portrait: Boolean = false)` and `SkeletonCard(large, portrait: Boolean = false)` pass `PORTRAIT_ASPECT` when portrait. For a portrait row the skeleton's thumbnail width is the same width rule `MediaRow` uses for a portrait thumbnail (step 3), so a row does not jump. Add `testTag("skeleton-thumb")` on the skeleton thumbnail so tests can measure it.
2. `Media.kt`: `loadingSkeletons(layout, count = 12, portrait: Boolean = false)` and `moreSkeletons(layout, portrait = false)` pass it on.
3. `Media.kt` rows: `MediaRow(..., portrait: Boolean = false)`: a portrait row's `Thumbnail` uses `aspect = PORTRAIT_ASPECT` and a width that keeps the 16:9 row's height (`thumbnail * 9 / 16 * 2 / 3`, i.e. same height, narrower), so rows keep one height in a mixed list. `MediaEntry` passes `portrait` to `MediaRow` too; update its KDoc (rows now follow it).
4. Call sites (pass `portrait = true` where the list is known to be comics):
   - `BrowsePages.kt`: both `loadingSkeletons`/`moreSkeletons` on a comic section (`section?.type == ContentType.COMIC`, same condition as the entries);
   - `BrowseResults.kt`: when the results are scoped to the comic type (find how the scope/type is known there; if only mixed, leave 16:9);
   - `BrowseCatalogUi.kt` line ~222: `SkeletonCard(portrait = type == ContentType.COMIC)`, and `SkeletonShelf` when its type is known;
   - `ComicVolumes.kt` lines ~137 and ~262: `portrait = true` only where the entries drawn after loading are portrait cards; chapter rows that are plain rows with a number leading (`ChapterRow`) keep the row skeleton as is - check what `ChapterRow` draws and match it;
   - `LibraryScreen.kt`/`TagScreen.kt`: only if a comic-only view exists with its own skeleton; otherwise none.
5. `HistorySection.kt`: pass `portrait = item.type == ContentType.COMIC` to `MediaEntry`. The loading skeleton stays 16:9 (mixed list).
6. `ComicPortraitTest.kt` (ui jvmTest):
   - `aPortraitSkeletonCardIsTwoByThree`: render `SkeletonCard(portrait = true)` in a 200dp wide box; `skeleton-thumb` bounds height / width == 1.5 (+-0.01); `SkeletonCard()` gives 9/16.
   - `aPortraitSkeletonRowMatchesAPortraitRow`: `SkeletonRow(portrait = true)` thumb size equals the thumbnail size of `MediaRow(comicItem, {}, portrait = true)` (tag the row thumbnail in `MediaRow` as `row-thumb` if it has no tag).
   - `historyShowsAComicAsAPortraitCard`: seed history (`db.history().upsert(HistoryEntry(..., ContentType.COMIC, ...))` like `ComicVolumesTest.read`) with one comic and one video, render `HistorySection` in grid density (see `HistorySettingsTest`/`LayoutSectionsTest` for how a section is rendered and density set); assert the comic card's artwork is taller than wide and the video's is 16:9 (tag or find the `Thumbnail` nodes; prefer adding `testTag("thumb")` inside `Thumbnail`'s Box if none exists).
7. `CoverViewer.kt`: make `onChange: (() -> Unit)?`; when null the viewer shows no Change action. `ComicVolumes.kt`'s volume viewer (`CoverViewer(own ?: art, volumeTitle(b, v), {}, null)`) passes `null`, so the volume viewer has no dead button. Add `aVolumeCoverViewerHasNoChangeButton` to `ComicPortraitTest` or `ComicVolumesTest` (open the volume menu with a right click, View cover, assert no Change node).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ComicPortraitTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*BrowseShelvesTest*' --tests '*ComicVolumesTest*' --tests '*ItemMenuTest*' --tests '*MediaSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm
```

## Risks
- `SkeletonRow`/`SkeletonCard` measure like `MediaRow`/`MediaCard` ("keep in step" KDoc): change both sides together.
- A portrait row thumbnail narrower than today's must not break `MediaSemanticsTest` or layout tests that measure rows; run them.
- 001.1 changed `ItemMenuBody`/`offerLook` in `Media.kt` and 001.3 rewrote `VolumeBook` in `ComicVolumes.kt`: start from the merged branch and touch only the functions listed here.
