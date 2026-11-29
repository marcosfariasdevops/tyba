---
id: 001.1
title: "Series page: show the volume and season shelf even with only one (#387)"
wave: 001
depends_on: []
---

## Goal

A comic with one volume and a video series with one season show their shelf (cover, label) and use the same layout as a series with several: on a phone the shelf row above the entries, from a medium pane the shelf grid on the left and the entries on the right (`volume-panes`). A series with no volume or season data keeps today's plain list. Issue #387; settled decisions in `docs/features/ui-batch/grill.md` (decision 7).

## Scope

In scope:
- One rule in `sharedLogic` that says whether a `ShelfState` shows its shelf, used by the phone layout (`shelfVolumes`) and the split-pane decision (`SeriesScreen`).
- A new ADR (0114) that amends ADR 0080, 0088 and 0103 on the "more than one" rule, the index regenerated, and the three older ADRs' Status lines naming 0114.
- Tests for one volume, one season and no volume data.

Not in scope: music and podcast series (they keep the tabs of ADR 0066, `seriesBody` in `SeriesScreen.kt` with `sections.size > 1` stays as it is); how volumes are computed (`volumesOf` in `Volumes.kt` stays as it is); any extension API change.

### The rule (decided here)

Today the shelf shows only when `st.volumes.size > 1`. The volumes come from `volumesOf` (`sharedLogic/src/commonMain/kotlin/library/Volumes.kt`), whose `VolumeKind` says where a volume came from:
- `SOURCE`: one of the source's sections (only used as a shelf with two or more sections; with one section it is only the placeholder while the walk of every chapter runs, or after it failed).
- `NUMBERED`: the chapters' own volume/season numbers (`EntryRef.section`). This is real volume/season data.
- `CUSTOM` (and `LOOSE`, "Other chapters", which only ever follows CUSTOM or NUMBERED volumes): the user's own volumes. Real data.
- `BLOCK`: blocks of N chapters made up because the source has no volumes. Not data.

New rule: the shelf shows when there are two or more volumes, or when the only volume is `NUMBERED` or `CUSTOM`. A single `BLOCK` volume (a short series without volume data) or a single `SOURCE` volume (walk still running or failed) keeps the plain list. Two or more volumes of any kind keep showing the shelf, as today.

## Files

- `sharedLogic/src/commonMain/kotlin/library/SeriesShelf.kt` (add the rule to `ShelfState`)
- `sharedLogic/src/commonTest/kotlin/library/SeriesShelfTest.kt` (or a new `sharedLogic/src/commonTest/kotlin/library/ShelfShownTest.kt`)
- `sharedUI/src/commonMain/kotlin/SeriesShelf.kt` (`shelfVolumes`, line ~290, and its KDoc "from two volumes")
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt` (`volumePanes`, line ~332)
- `sharedUI/src/jvmTest/kotlin/ComicVolumesTest.kt`
- `sharedUI/src/jvmTest/kotlin/SeasonShelfTest.kt`
- `docs/adr/0114-a-single-volume-is-a-shelf-too.md` (new)
- `docs/adr/0080-comic-volume-shelf.md`, `docs/adr/0088-volumes-without-source-support-and-own-volumes.md`, `docs/adr/0103-season-shelf.md` (Status line only: append "Amended by [0114](0114-a-single-volume-is-a-shelf-too.md): one volume with volume data is a shelf.")
- `docs/adr/README.md` (regenerated)

## Steps

1. In `sharedLogic/src/commonMain/kotlin/library/SeriesShelf.kt`, add to `ShelfState` a public computed property with KDoc, for example:
   ```kotlin
   /** The shelf is drawn (ADR 0114): two or more volumes, or one that carries volume data (the chapters' own numbers or the user's volumes); a lone block or a section still being walked lists the entries plainly. */
   val shelved: Boolean get() = volumes.size > 1 || volumes.singleOrNull()?.volume?.kind.let { it == VolumeKind.NUMBERED || it == VolumeKind.CUSTOM }
   ```
   Pick a name that does not clash with `SeriesBody.shelved` (that one means "the series type uses a shelf at all"), e.g. `showsShelf`.
2. Write the core test first: build `ShelfState(volumes = ...)` values directly (`ShelfVolume` and `Volume` are public data classes) and assert `showsShelf` for: no volumes (false), one `BLOCK` (false), one `SOURCE` (false), one `NUMBERED` (true), one `CUSTOM` (true), two `BLOCK` (true), two `SOURCE` (true). If constructing `ShelfVolume` by hand is awkward, drive a real `SeriesShelf` as `SeriesShelfTest` does (its `pagedCode(count, sectionOf = ...)` helper makes a one-section source whose chapters carry a volume number, or none) and assert on `state.value.showsShelf` after the walk.
3. In `sharedUI/src/commonMain/kotlin/SeriesShelf.kt`, `shelfVolumes`: replace `if (st.volumes.size > 1)` with `if (st.showsShelf)` and fix the KDoc ("the shelf in a row (from two volumes)" -> "when [ShelfState.showsShelf]").
4. In `sharedUI/src/commonMain/kotlin/SeriesScreen.kt`: `val volumePanes = body.shelved && shelfState?.showsShelf == true && paneSizeClass(mainWidth).atLeastMedium`. Keep the `why:` comment and add "ADR 0114".
5. UI tests (`runDesktopComposeUiTest`, by text, content description and test tag; no mocks; `testLibrary(db)` and an unsigned extension as the existing tests do):
   - `ComicVolumesTest`: add a second extension code (a new `val` next to `code`) with one section and two chapters that both carry `section: 1`; assert at 420 dp that the shelf shows (`hasTestTag("volume-volume:1")`, the `volume-<id>` tag `VolumeBook` uses; check the exact tag in `VolumeBook`) and the chapter rows are listed; at 1300 dp with `testShell(rail = true, large = true)` assert `hasTestTag("volume-panes")`.
   - `ComicVolumesTest`: a series with one section and two chapters without `section` (no volume data, one BLOCK) shows the chapters and no `volume-shelf`/`volume-panes`/`volume-block:1` node, at 420 and 1300 dp.
   - `SeasonShelfTest`: one section, episodes carrying `section: 1`: the season shelf shows (`hasText("Season 1")`) and on 1300 dp `volume-panes` exists.
   Assert absence with `onAllNodes(hasTestTag(...)).assertCountEquals(0)` after the entries have appeared (wait for an entry first, then assert, so the check does not pass before anything loaded).
6. ADR: create `docs/adr/0114-a-single-volume-is-a-shelf-too.md` in the house style (look at 0103 for the shape): `# 0114: A single volume or season is a shelf too`, `Status: accepted, 2026-11-29. Amends [0080](0080-comic-volume-shelf.md), [0088](0088-volumes-without-source-support-and-own-volumes.md) and [0103](0103-season-shelf.md). Issue #387.`, then Context (the shelf needed more than one volume, so a one-volume comic or one-season show looked unlike the rest and lost the cover and the split pane), Decision (the rule above, same layout as several volumes, a lone block or a still-walking section stays a plain list), Consequences (a one-volume series shows its cover twice on wide windows: the header poster and the shelf; ADR 0080's "a source that puts every chapter in one section shows no shelf" now holds only when the chapters carry no volume numbers and the user made no volumes). Do not edit the body of 0080, 0088 or 0103; only append the "Amended by" sentence to their Status line.
7. Regenerate the index: `sh scripts/check/adr-index.sh > docs/adr/README.md`.
8. `tyba-gradle spotlessApply`, commit per step with Conventional Commits headers (e.g. `feat(series): show the shelf for a single volume or season`, `docs(adr): 0114 a single volume is a shelf too`). The implementer's final commit ends with `Closes #387`.

## Acceptance

```sh
tyba-gradle :sharedLogic:jvmTest --tests '*SeriesShelfTest' --tests '*ShelfShownTest'
tyba-gradle :sharedUI:jvmTest --tests '*ComicVolumesTest' --tests '*SeasonShelfTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
test -f docs/adr/0114-a-single-volume-is-a-shelf-too.md
```

(If the core test lives only in `SeriesShelfTest`, drop the `--tests '*ShelfShownTest'` filter; Gradle fails on a filter that matches nothing.)

## Risks

- Screenshot goldens (`:sharedUI:verifyScreenshots`) cover Feed, Library, Browse and Subscriptions only, not the series page, so no golden should change; if one does, look at it and re-record with `tyba-gradle :sharedUI:recordScreenshots`.
- A one-section series flips from the plain list to the shelf when its walk finishes and finds volume numbers. That already happens for several volumes; no new flicker is added for series without data.
- The media link page's series tab draws the same body (`seriesBody`), so it shows the one-volume shelf too; that is intended.
- Do not touch `Settings*`, `LanguageFlag.kt`, `Extension*` files: sibling plans own them.
