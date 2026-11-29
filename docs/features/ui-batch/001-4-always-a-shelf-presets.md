---
id: 001.4
title: "Series page: always a shelf, group-size presets and the global setting (#387, part 1)"
wave: 001
depends_on: []
---

## Goal

Every comic or video series with chapters or episodes shows its volume/season shelf, also with one volume, one block, or while the source walk still runs; the plain list goes away. Wide windows use the list-detail panes for one volume as for several. The global "per group" settings become a choice of presets plus "Custom" (a free number 5..100): chapters 10, 15, 20 (default 10); episodes 12, 13, 24, 26 (default 12). A new ADR 0114 states every rule of #387 (including the per-work part that plan 002.2 builds). Issue #387; the settled spec is decision 7 in `docs/features/ui-batch/grill.md`, which supersedes the issue text (the issue's "a work with no volume data keeps the plain list" no longer holds).

This is part 1 of #387. Part 2 (plan 002.2: the per-work "Organize in..." override, synced, and forcing presets over source volumes) runs in wave 002. Do not write `Closes #387` here. The batch branch name carries no issue number, so the commit-msg hook adds nothing: put `Refs #387` in each commit body yourself.

## Scope

In scope:
- `shelfVolumes` (sharedUI `SeriesShelf.kt`) shows the shelf whenever there is at least one volume, unless the work has no chapters at all (then today's empty state, no shelf, no heading).
- The split-pane decision in `SeriesScreen.kt` uses the same rule (one volume is enough).
- Presets in core, the episode default 25 -> 12, a shared `GroupSizeRange = 5..100`.
- A new group-size row and dialog (presets + Custom) used by the reader's *Chapters per group* row, a new *Episodes per group* row in Settings › Appearance › Layout, and the block menu's *Chapters/Episodes per group* dialog on the series page (it keeps editing the global pref in this plan; 002.2 turns it into the per-work menu).
- ADR 0114 (whole decision 7), "Amended by" on 0080, 0088, 0103, regenerated index.
- Strings in `values`, `values-pt`, `values-zh`.

Not in scope (plan 002.2): any per-work storage, the "Organize in..." menu, forcing blocks over source volumes, Room or sync changes. Music and podcast series keep their tabs (ADR 0103). Do not touch `sharedUI/src/commonMain/kotlin/SettingsScreen.kt` (plan 002.1 edits `ChoiceRow`/`ChoiceDialog` there); the new dialog lives in a new file.

## Files

- `sharedLogic/src/commonMain/kotlin/library/Volumes.kt` (presets, range, episode default)
- `sharedLogic/src/commonMain/kotlin/library/SeriesShelf.kt` (`ShelfState.noEntries`)
- `sharedLogic/src/commonTest/kotlin/library/VolumesTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/SeriesShelfTest.kt`
- `sharedUI/src/commonMain/kotlin/SeriesShelf.kt` (`shelfVolumes`, remove `ChaptersPerGroupOptions`/`ChaptersPerGroup`, `VolumeDialog.BlockSize` uses the new dialog)
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt` (split-pane rule, around line 332)
- `sharedUI/src/commonMain/kotlin/GroupSize.kt` (new: `GroupSizeRow`, `GroupSizeDialog`, `CustomGroupSizeField`)
- `sharedUI/src/commonMain/kotlin/ReaderDefaults.kt` (the chapters row)
- `sharedUI/src/commonMain/kotlin/AppearanceSettings.kt` (the episodes row in the Layout section)
- `sharedUI/src/commonMain/kotlin/Setting.kt` (new `Setting.seriesEpisodesPerGroup`; hint on `readerPerGroup`)
- `sharedUI/src/commonMain/composeResources/values/strings_series.xml`, `values-pt/strings_series.xml`, `values-zh/strings_series.xml`
- `sharedUI/src/jvmTest/kotlin/ComicOwnVolumesTest.kt`, `sharedUI/src/jvmTest/kotlin/SeasonShelfTest.kt`, `sharedUI/src/jvmTest/kotlin/GroupSizeTest.kt` (new)
- `docs/adr/0114-every-work-is-a-shelf-grouped-by-presets.md` (new), `docs/adr/0080-comic-volume-shelf.md`, `docs/adr/0088-volumes-without-source-support-and-own-volumes.md`, `docs/adr/0103-season-shelf.md` (Status lines only), `docs/adr/README.md` (regenerated)

## Steps

Read first: `sharedLogic/src/commonMain/kotlin/library/Volumes.kt`, `.../library/SeriesShelf.kt`, `sharedUI/src/commonMain/kotlin/SeriesShelf.kt`, `SeriesScreen.kt` lines 180-350, `ReaderDefaults.kt`, `AppearanceSettings.kt`, `Setting.kt` (the `add(...)` registry), `SettingsScreen.kt` (`SettingRow`, `ChoiceDialog` as the pattern to copy; do not edit it), ADRs 0080, 0088, 0103, and `docs/testing.md`.

1. Core (`Volumes.kt`):
   - `public val GroupSizeRange: IntRange = 5..100`; both prefs decode with `n in GroupSizeRange`.
   - `EpisodeBlockPref` default 25 -> 12 (stored values are kept; a stored 25 now reads as a custom 25). `VolumeBlockPref` stays 10.
   - `public val ChapterBlockPresets: List<Int> = listOf(10, 15, 20)`, `public val EpisodeBlockPresets: List<Int> = listOf(12, 13, 24, 26)`, `public fun blockPresetsOf(type: ContentType): List<Int>` (comic -> chapters, else episodes, like `blockPrefOf`). KDoc each.
   - `volumesOf` is unchanged.
2. Core (`SeriesShelf.kt`): add to `ShelfState` a computed `val noEntries: Boolean get() = volumes.isEmpty() || volumes.all { it.complete == true && it.chapters.isEmpty() && !it.more }` with KDoc "the work has no chapters at all: every volume is known and empty". A volume still loading (`complete == null`) or failed (`complete == false`) is not "no entries", so an error still shows under the heading.
3. Shelf UI (`sharedUI/.../SeriesShelf.kt`, `shelfVolumes`): replace `if (st.volumes.isEmpty())` with `if (st.noEntries)` (same EmptyState item) and drop the `st.volumes.size > 1` condition, so the `"shelf"` item is always added before `volumeChapters`. While the walk runs, the shelf shows the one source volume and its loaded chapters, then the walked volumes replace it (today's flow). Update the KDoc ("the shelf in a row, then the chosen volume's chapters") and the `why:` at the top only if it states "from two volumes".
4. Panes (`SeriesScreen.kt` ~line 332): `val volumePanes = body.shelved && shelfState != null && !shelfState.noEntries && paneSizeClass(mainWidth).atLeastMedium`; keep the `why:` comment, adding "one volume or several".
5. Group size UI, new file `sharedUI/src/commonMain/kotlin/GroupSize.kt` (`// why: ADR 0114, presets cover the usual season and volume lengths; Custom keeps any size from 5 to 100`):
   - `@Composable internal fun CustomGroupSizeField(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier)`: `OutlinedTextField`, single line, `KeyboardOptions(keyboardType = KeyboardType.Number)`, label `series_group_custom_label`, supporting text `series_group_custom_hint` ("From 5 to 100"), `isError` when the text is not blank and `groupSizeOf(text) == null`; testTag `group-size-custom`.
   - `internal fun groupSizeOf(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in GroupSizeRange }`.
   - `@Composable internal fun groupSizeLabel(value: Int, presets: List<Int>): String`: the number when it is a preset, else `stringResource(Res.string.series_group_custom_value, value)` ("Custom: %1$d").
   - `@Composable internal fun GroupSizeDialog(title: String, presets: List<Int>, value: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit)`: an `AlertDialog` built like `ChoiceDialog` in `SettingsScreen.kt` (heading semantics on the title, a `selectableGroup` column of `ListItem`s with a leading `RadioButton`, transparent container). One row per preset (label: the number; testTag `group-size-$n`); tapping it calls `onPick(n)` and closes. A last row "Custom" (`series_group_custom`, testTag `group-size-custom-option`), selected initially when `value !in presets`; when selected, `CustomGroupSizeField` shows under it, prefilled with `value` when custom. Buttons: Cancel (`common_cancel`) always; Save (`common_save`) only while Custom is selected, enabled when `groupSizeOf(text) != null`, then `onPick` and close.
   - `@Composable internal fun GroupSizeRow(setting: Setting, library: Library, presets: List<Int>)`: `val pref = rememberPref(library, setting.prefOf<Int>())`; `SettingRow(setting, hint = groupSizeLabel(pref.value, presets), onClick = { open = true })` and the dialog writing `pref::set` (the status line shows the current value, as `ChoiceRow` does; the setting's own hint, if any, goes in the dialog as `ChoiceRow` does with `hint`: add an optional `hint: String?` parameter to `GroupSizeDialog` shown above the list).
6. Settings rows:
   - `ReaderDefaults.kt`: `GroupSizeRow(Setting.readerPerGroup, library, ChapterBlockPresets)` replaces the `ChoiceRow`.
   - `Setting.kt`: `val seriesEpisodesPerGroup = add(SettingsSection.LAYOUT, Res.string.series_season_per_group, Res.string.series_season_per_group_hint, pref = EpisodeBlockPref)`, placed right after `closeMinimizes` (the registry order is the page order). Give `readerPerGroup` the hint `series_volume_per_group_hint`.
   - `AppearanceSettings.kt`, `SettingsSection.LAYOUT`: `GroupSizeRow(Setting.seriesEpisodesPerGroup, library, EpisodeBlockPresets)` after the close row, before the `SettingNote`. Settings search finds it through the registry with no other change.
7. Block menu (`sharedUI/.../SeriesShelf.kt`): delete `ChaptersPerGroupOptions` and `ChaptersPerGroup` (and the now-unused imports: `SegmentedButton`, `SegmentedButtonDefaults`, `SingleChoiceSegmentedButtonRow`, `common_done` if unused). `VolumeDialog.BlockSize` renders `GroupSizeDialog(stringResource(words.perGroup), blockPresetsOf(type), perGroup.value, perGroup::set, close)` with `type = body.info?.series?.type ?: ContentType.COMIC`.
8. Strings, in `values/strings_series.xml`, `values-pt/strings_series.xml` and `values-zh/strings_series.xml` (translate; keep the `%1$d` placeholders):
   - `series_group_custom` "Custom" / "Personalizado" / "自定义"
   - `series_group_custom_value` "Custom: %1$d" / "Personalizado: %1$d" / "自定义：%1$d"
   - `series_group_custom_label` "Number per group" / "Quantidade por grupo" / "每组数量"
   - `series_group_custom_hint` "From 5 to 100" / "De 5 a 100" / "5 到 100"
   - `series_volume_per_group_hint` "How many chapters each group holds when the source has no volumes" / "Quantos capítulos cada grupo tem quando a fonte não tem volumes" / "来源没有分卷时每组包含的章节数"
   - `series_season_per_group_hint` "How many episodes each group holds when the source has no seasons" / "Quantos episódios cada grupo tem quando a fonte não tem temporadas" / "来源没有分季时每组包含的集数"
9. Tests (no mocks, `docs/testing.md`; Room-backed screens need no `waitUntil` beyond what the existing tests in the same file use for the extension's async answers):
   - `VolumesTest`: `aVideoSeriesBlocksByTwentyFiveEpisodesAndAComicByItsChapterPref` becomes twelve episodes (`EpisodeBlockPref.default == 12`); add `presetsOfEachKind` (`blockPresetsOf(COMIC) == [10, 15, 20]`, `blockPresetsOf(VIDEO) == [12, 13, 24, 26]`, every preset in `GroupSizeRange`, both defaults are presets).
   - `SeriesShelfTest`: `aVideoSeriesBlocksByTheEpisodePref` expects blocks of 12 by default (60 episodes -> five blocks of 12) before it sets 50; add `aWorkWithNoChaptersHasNoEntries` (a one-section extension that returns no items: after `walk == DONE`, `noEntries` is true) and `oneBlockIsStillAVolume` (8 chapters: one BLOCK volume, `noEntries` false). Follow the file's `run(pagedCode(...))` helpers; `pagedCode(0)` already returns one empty page.
   - `ComicOwnVolumesTest`: `aSingleVolumeShowsNoShelfButKeepsTheDownloadHeading` becomes `aSingleBlockStillShowsTheShelf` (count 8: `volume-block:1` exists and is selected, "Download volume" shows, chapter 8 listed); `withoutAShelfNewVolumeIsInThePageMenu` becomes `newVolumeIsInThePageMenu` (drop the `hasNo(volume-new)` assertion: the tile now exists); add `aWorkWithNoChaptersKeepsTheEmptyState` (count 0: no `volume-shelf`, the text of `Res.string.series_empty_chapter` shows, see `Entries.kt` `emptyRes()`); add `oneVolumeOnAWidePageUsesThePanes` at `runDesktopComposeUiTest(1300, 900)` with count 8: `volume-panes` exists.
   - `SeasonShelfTest`: add a one-section, one-season case (a second extension code string with one section `s1`, no `section` numbers on entries and 3 episodes, or with `section: 1`): `theOnlySeasonIsStillAShelf` (a `volume-` tag on the shelf exists and is selected) and at 1300 dp `oneSeasonOnAWidePageUsesThePanes`.
   - `GroupSizeTest` (new, `runComposeUiTest` with `TestHost` and `testLibrary()` as `ReaderSettingsTest`/`AppearanceSettingsTest` do; render `ReaderDefaultsSettings(lib, SettingsSection.READER_READING)` and `AppearanceSettings(lib, SettingsSection.LAYOUT)`): the chapters row shows "10"; picking `group-size-15` stores 15 (`lib.pref(VolumeBlockPref).first()`); Custom with "42" + Save stores 42 and the row shows "Custom: 42"; "4" and "101" leave Save disabled; the episodes row shows "12" and offers 12, 13, 24, 26.
10. ADR `docs/adr/0114-every-work-is-a-shelf-grouped-by-presets.md` (check `ls docs/adr` first; take the next free number if 0114 is taken and use it everywhere below; plan 002.1 expects 0115 to be free after this):
    - Title `# 0114: Every work with entries is a shelf, grouped by presets or per work`.
    - `Status: accepted, 2026-11-29. Amends [0080](0080-comic-volume-shelf.md), [0088](0088-volumes-without-source-support-and-own-volumes.md) and [0103](0103-season-shelf.md). Issue #387.`
    - Context: a source of one section, or a work of one volume, showed a plain list (ADR 0080 consequence, `size > 1`), so the page looked different by source; free 5..100 block sizes made users guess; anime seasons run 12, 13, 24 or 26 episodes.
    - Decision, all of grill decision 7: every comic and video series with chapters or episodes shows the shelf, also with one volume or block and while the walk runs; a work with no chapters keeps the empty state; from a medium pane the list-detail panes for one volume as for several; *Chapters per group* presets 10, 15, 20 (default 10) and *Episodes per group* 12, 13, 24, 26 (default 12, was 25), plus Custom 5..100, synced settings as before (the episodes row now in Settings › Appearance › Layout); per work, *Organize in...* on the series page overrides the size for that work only, can force the preset blocks over the source's volumes or seasons and links to the own-volume actions; it is library data like own volumes (a `series_grouping` table, synced with History and carried in backups' Titles section, per source like own volumes); order of the volumes: own volumes, else forced blocks, else the source's sections, else the chapters' volume numbers, else blocks of the work's size or the global one.
    - Consequences: a work of one section always walks its list (as before), now always drawn as a shelf; a stored 25 episodes is kept and shows as Custom; one more synced table (database 42).
    - Append to the Status line of 0080: ` Amended by [0114](0114-every-work-is-a-shelf-grouped-by-presets.md): a shelf also for one volume and one section.`; of 0088: ` Amended by [0114](...): presets, a per-work size and forced blocks.`; of 0103: ` Amended by [0114](...): one season is a shelf; episodes per group 12 by default, with presets.` Do not edit their bodies.
    - `sh scripts/check/adr-index.sh > docs/adr/README.md`.
11. `tyba-gradle spotlessApply`, then commit per step with Conventional Commits headers, e.g. `feat(series): always a shelf, also for one volume`, `feat(series): group-size presets and Custom`, `docs(adr): 0114 every work is a shelf`. Every commit body carries `Refs #387` (not `Closes`; plan 002.2 closes it).

## Acceptance

```sh
tyba-gradle :sharedLogic:jvmTest --tests '*VolumesTest' --tests '*SeriesShelfTest'
tyba-gradle :sharedUI:jvmTest --tests '*ComicOwnVolumesTest' --tests '*SeasonShelfTest' --tests '*ComicVolumesTest' --tests '*GroupSizeTest' --tests '*SettingsSearchTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
test -f docs/adr/0114-every-work-is-a-shelf-grouped-by-presets.md
grep -q 'Amended by \[0114\]' docs/adr/0080-comic-volume-shelf.md
grep -q 'Amended by \[0114\]' docs/adr/0088-volumes-without-source-support-and-own-volumes.md
! grep -rq 'ChaptersPerGroupOptions' sharedUI/src
grep -q 'series_group_custom' sharedUI/src/commonMain/composeResources/values-pt/strings_series.xml
grep -q 'series_group_custom' sharedUI/src/commonMain/composeResources/values-zh/strings_series.xml
```

## Risks

- File overlap with later plans: plan 002.2 (wave 002) edits `Volumes.kt`, both `SeriesShelf.kt`, `SeriesScreen.kt`, `GroupSize.kt` and the three `strings_series.xml` after this merges, so keep the names above stable (`GroupSizeDialog`, `CustomGroupSizeField`, `groupSizeOf`, `blockPresetsOf`, `GroupSizeRange`, `ShelfState.noEntries`). Plan 002.1 edits `SettingsScreen.kt`; this plan must not touch it.
- Existing tests that assumed "no shelf for one volume" (`ComicOwnVolumesTest`, maybe others found by `grep -rn "volume-shelf\|volume-block:1" sharedUI/src/jvmTest`) must be updated, not deleted.
- `SettingsSearchTest`, `SettingsSearchFocusTest` and `ScreensSemanticsTest` iterate the setting registry or count headings; the new row is not a heading. If one counts rows of the Layout page, update its expectation.
- Changing the episode default changes the shelf of every video series without a stored value (25 -> 12 per block). Intended (grill 7).
- `SeriesShelfTest.aVideoSeriesBlocksByTheEpisodePref` waits on `volumes.size == 3`; with the new default the first wait must be `== 5`.
- The ADR describes the per-work rules plan 002.2 builds; both land in the same batch branch before `dev`, so the tree on `dev` matches it.
