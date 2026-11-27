---
id: 001.3
title: "Tracking: a score scale per media type"
wave: 001
depends_on: []
---

## Goal
Issue #250. The score scale is one user-wide setting (`ScoreScalePref`). Make it one synced scale per kind of media: series and videos, podcasts, music, comics. Defaults: music `POINT_10`, comics `STARS_5`, the others `POINT_10`. A user who had set the old global scale gets that value on every kind, once. Stored scores stay 0-100, so no data migration. Every place that shows or enters a score uses the scale of that work's type.

## Scope
In: the prefs and the one-time seed in sharedLogic, the start-up call, the series page, the library dialog's caller, the tracking grid, the statistics page, Settings rows, strings, tests, ADR 0098.
Not in: `ScoreScale` itself (its steps, `format`, `snap`), stored scores, tracker sync (#182).

## Files
- `sharedLogic/src/commonMain/kotlin/library/Tracking.kt`
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt`
- `sharedLogic/src/commonTest/kotlin/library/ScoreScaleTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt`
- `sharedUI/src/commonMain/kotlin/TrackingSection.kt`
- `sharedUI/src/commonMain/kotlin/TrackingStatsPage.kt`
- `sharedUI/src/commonMain/kotlin/PlaybackSettings.kt`
- `sharedUI/src/commonMain/kotlin/SettingsCatalogue.kt`
- `sharedUI/src/jvmTest/kotlin/ScoreScaleUiTest.kt` (new)
- `sharedUI/src/jvmTest/kotlin/HistorySettingsTest.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_tracking.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_tracking.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_tracking.xml`
- `docs/adr/0098-score-scale-per-media-type.md` (new)
- `docs/adr/0070-tracking-lists.md`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #250`, except the last commit of this plan, which ends with `Closes #250`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- `Tracking.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`): `public enum class ScoreScale(steps)` with `POINT_10, POINT_10_DECIMAL, POINT_100, STARS_5, FACES_3`, `format`, `snap`; `public val ScoreScalePref: Pref<ScoreScale> = enumPref("tracking.scoreScale", PrefScope.SYNCED, ScoreScale.POINT_10)`. `Library.set(p, v)` deletes the key when `v == p.default`, so a stored `tracking.scoreScale` row means the user picked a non-default scale.
- Readers of `ScoreScalePref`: `SeriesScreen.kt` (`val scale = rememberPref(library, ScoreScalePref).value`, passed to `LibraryDialog(..., scale = scale, ...)`), `TrackingSection.kt` (`val scale = rememberPref(library, ScoreScalePref).value`, used by `TrackedCard(library, w, scale)` and `TrackingStatsPage(all, type, scale)`), `SettingsCatalogue.kt` (`val trackingScale = add(SettingsSection.HISTORY, Res.string.tracking_scale, Res.string.tracking_scale_hint, pref = ScoreScalePref)`), `PlaybackSettings.kt` (`ChoiceRow(Setting.trackingScale, library, ScoreScale.entries.map { it to stringResource(it.label) })` in the HISTORY section). `TrackingStatsPage(rows, type: ContentType?, scale, onBack)`.
- `ContentType` (extension-api): `VIDEO, LIVE, PODCAST, MUSIC, COMIC`.
- `Startup.kt` `Library.start(...)`: `attempt { seedTrackingOnce() }` in the first `scope.launch`.
- `PrefRegistry.kt` (sharedLogic commonTest): `CoreFamilies` lists pref-building functions as `"<File>Kt.<function>"`; `AllPrefs` lists one instance of every pref (it has `TrackSeriesPref, ScoreScalePref, TrackingSeededPref`). `PrefTest.everyDeclaredPrefIsListedAndScoped` and `everyPrefRoundTrips` read them.
- `SettingsCataloguePrefTest`: no two catalogue entries may share a pref key, and no title or hint may be a format string.

### 1. Tests first (red)
`sharedLogic/src/commonTest/kotlin/library/ScoreScaleTest.kt` (use `testLibrary()` from `:testing` and `runTest` as `PrefTest` does), against:
```kotlin
/** The kinds of media that have a score scale of their own, in Settings order (#250). LIVE shares VIDEO's. */
public val ScoreScaleTypes: List<ContentType> = listOf(ContentType.VIDEO, ContentType.PODCAST, ContentType.MUSIC, ContentType.COMIC)
/** How scores of [type] show and are entered; stored scores are 0-100 whatever the scale. Comics default to 5 stars, the rest to 10 points. */
public fun scoreScalePref(type: ContentType): Pref<ScoreScale>
/** The old user-wide scale (before #250); read once by [seedScoreScales], then deleted. */
internal val LegacyScoreScalePref: Pref<ScoreScale>
/** Copies a stored [LegacyScoreScalePref] onto every type that has no scale of its own, then deletes it. Runs at every start; does nothing without the old row. */
internal suspend fun Library.seedScoreScales()
```
Tests: `defaultsPerType` (VIDEO, LIVE, PODCAST, MUSIC -> POINT_10; COMIC -> STARS_5); `liveSharesTheVideoScale` (same key); `keysAreDistinctPerKind`; `anOldGlobalScaleSeedsEveryTypeOnce` (store `POINT_100` under the legacy key, seed, every type reads POINT_100 and the legacy row is gone; seeding again changes nothing); `aTypeWithItsOwnScaleKeepsIt` (COMIC set to FACES_3 before the seed stays FACES_3, the others get the legacy value); `noOldScaleNoChange`; `starsHaveFiveSteps` (`ScoreScale.STARS_5.steps == listOf(20, 40, 60, 80, 100)` and `snap(75) == 80`).
`sharedUI/src/jvmTest/kotlin/ScoreScaleUiTest.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui`, `runComposeUiTest` + `TestHost(testLibrary())` as in `TrackingTagsTest`): `LibraryDialog` opened with `scale = ScoreScale.STARS_5` has a `score-slider` node whose `SemanticsProperties.ProgressBarRangeInfo` range is `0f..5f` with 4 steps; and the HISTORY settings (`PlaybackSettings(library, SettingsSection.HISTORY)`) show one scale row per type, with the comics row reading "5 stars" by default.
Update `PrefRegistry.kt`: `CoreFamilies` gets `"TrackingKt.scoreScalePref"`; in `AllPrefs` replace `ScoreScalePref` with `LegacyScoreScalePref, scoreScalePref(ContentType.COMIC)` (add the import).

### 2. sharedLogic (green)
- In `Tracking.kt`: remove `ScoreScalePref`; add the declarations above. Keys: `tracking.scoreScale.video` (VIDEO and LIVE), `.podcast`, `.music`, `.comic`, all `PrefScope.SYNCED` (they travel with sync and backups like the old one). `LegacyScoreScalePref = enumPref("tracking.scoreScale", PrefScope.SYNCED, ScoreScale.POINT_10)`.
- `seedScoreScales`: read the legacy row with `db.settings().get(LegacyScoreScalePref.key)`; return if null or undecodable (delete an undecodable one); for each of `ScoreScaleTypes` whose own key has no row, `set(scoreScalePref(t), legacy)`; then `db.settings().delete(LegacyScoreScalePref.key)`. An old backup restored later brings the legacy row back and the next start seeds again, which is the intent.
- `Startup.kt`: `attempt { seedScoreScales() }` right before `attempt { seedTrackingOnce() }`.

### 3. sharedUI
- `SeriesScreen.kt`: `val scale = rememberPref(library, scoreScalePref(tracked?.type ?: info?.series?.type ?: ContentType.VIDEO)).value` (use the field the code already uses for the series' type; `rememberSeriesBody` takes `tracked?.type`).
- `TrackingSection.kt`: read the four scales once at the top (`val scales = ScoreScaleTypes.associateWith { rememberPref(library, scoreScalePref(it)).value }` and a local `fun scaleOf(t: ContentType) = scales.getValue(if (t == ContentType.LIVE) ContentType.VIDEO else t)`); `TrackedCard` gets `scaleOf(w.type)`.
- `TrackingStatsPage.kt`: take `scaleOf: (ContentType) -> ScoreScale` instead of `scale`; use `type?.let(scaleOf)`, else the one type of the rows when they share one (`rows.oneType()` exists), else `ScoreScale.POINT_10`.
- `SettingsCatalogue.kt`: replace `trackingScale` with `trackingScaleVideo`, `trackingScalePodcast`, `trackingScaleMusic`, `trackingScaleComic` (`SettingsSection.HISTORY`, each with its own title and `pref = scoreScalePref(...)`, the first with `Res.string.tracking_scale_hint` as hint).
- `PlaybackSettings.kt`: in the HISTORY section, a small sub-heading `stringResource(Res.string.tracking_scale)` (use the same header composable other sub-groups in that file use, e.g. `SectionHeader`) and the four `ChoiceRow(Setting.trackingScaleX, library, ScoreScale.entries.map { it to stringResource(it.label) })`.
- Strings in `strings_tracking.xml`: `tracking_scale_video` "Series and videos", `tracking_scale_podcast` "Podcasts", `tracking_scale_music` "Music", `tracking_scale_comic` "Comics" (pt: "Séries e vídeos", "Podcasts", "Música", "Quadrinhos"; zh: "剧集和视频", "播客", "音乐", "漫画"). Change `tracking_scale_hint` to "How scores show and are entered, for each kind of media" (and translate).
- `HistorySettingsTest.kt` line ~89 asserts the HISTORY catalogue titles ending in `"tracking_auto", "tracking_scale"`; replace `"tracking_scale"` with `"tracking_scale_video", "tracking_scale_podcast", "tracking_scale_music", "tracking_scale_comic"`.
- Search the repo for any other `ScoreScalePref` use and switch it (none outside the files above at planning time).

### 4. ADR 0098
`docs/adr/0098-score-scale-per-media-type.md`: Status accepted, 2026-11-27, Issue #250, amends [0070](0070-tracking-lists.md) (its "Score ... shown in the scale picked in Settings ... A synced setting"). Decision: one synced scale per kind (series and videos incl. live, podcasts, music, comics), defaults music 10 points and comics 5 stars, others 10 points; a stored old global scale seeds every kind without its own value once and is then deleted; stored scores stay 0-100; a list mixing kinds shows each card in its own scale, statistics over mixed kinds use 10 points. In ADR 0070's Status line add "and [0098](0098-score-scale-per-media-type.md) (a scale per media type)".

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*ScoreScaleTest*' --tests '*TrackingTest*' --tests '*PrefTest*' --tests '*PrefStateTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*ScoreScaleUiTest*' --tests '*TrackingTagsTest*' --tests '*HistorySettingsTest*' --tests '*SettingsCataloguePrefTest*' --tests '*SettingsSearchTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin
```

## Risks
- `PrefTest.everyDeclaredPrefIsListedAndScoped` fails until `PrefRegistry.kt` lists the new family and the legacy pref; read that test's failure message, it names what is missing.
- Sync peers on an older build read the old key only; they keep their own global value until updated, which ADR 0070 already accepts for settings.
