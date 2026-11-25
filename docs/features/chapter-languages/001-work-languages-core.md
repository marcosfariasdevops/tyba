---
id: 001.1
title: Per-work reading languages in core, and ADR 0089
wave: 001
depends_on: []
---

## Goal
Part of #194. End the commit message with `Refs #194`.

A work can have its own list of reading languages, which overrides Settings › Language › Reading languages (ADR 0075) for that work only. Every host call for that work sends this list:
- the extension sees it as `readingLanguages`;
- the host's `ContentFilter` keeps only entries in those languages.

This covers the series page, followed-series refresh, chapter downloads, the reader's next/previous chapter and media-link pages. The pick is a synced setting, so backups and sync carry it. Also write ADR 0089.

## Scope
In scope: the setting, the rule for the effective list, the per-call override in `ExtensionRuntime`, passing the list through `Series.kt`, dropping cached sections when the pick changes, tests, ADR 0089 and the PRD line.

Not in scope:
- all UI: the picker is 002.1, flags are 001.2;
- the MangaDex extension (it lives in tyba-extensions);
- one group per chapter number.

## Files
- `core/src/commonMain/kotlin/extension/ContentFilter.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/library/WorkLanguages.kt` (new)
- `core/src/commonMain/kotlin/library/Series.kt`
- `core/src/commonMain/kotlin/library/ChannelCacheDao.kt`
- `core/src/commonTest/kotlin/library/WorkLanguagesTest.kt` (new)
- `core/src/commonTest/kotlin/library/PrefRegistry.kt`
- `testing/src/jvmMain/kotlin/ModulePrefs.kt` (only if `PrefTest` or `UiPrefsTest` asks for a sample value)
- `docs/adr/0089-per-work-reading-languages.md` (new)
- `docs/PRD.md` (line 34)

## Steps
1. **`ContentFilter.kt`**: add next to `ReadingLanguagesPref`:
   ```kotlin
   /** The languages picked for one work (ADR 0089): comma-separated tags from its Series.languages; empty follows ReadingLanguagesPref. */
   public fun workLanguagesPref(source: String, seriesId: String): Pref<String> =
       stringPref("content.work.$source.$seriesId.languages", PrefScope.SYNCED)

   /**
    * The languages to ask for a work in (ADR 0089). [pick] (the stored value) when it names tags the work lists (all of it when the work
    * lists none); else the tags of [seriesLanguages] that [global] covers ([languageCovers]), in [global]'s order; none covered: the
    * work's first language. A work that lists no languages and has no pick gets [global].
    */
   public fun effectiveWorkLanguages(pick: String, global: List<String>, seriesLanguages: List<String>): List<String>
   ```
   Parse `pick` the way `readingLanguagesFor` does: split on `,`, trim, drop blanks, `distinct()`. Compare tags case-insensitively. The result keeps the work's own spelling of each tag (`pt-br` stays `pt-br`), because extensions pass these tags back to the source.
2. **`Runtime.kt`**: make the list overridable per call.
   - In `PRELUDE`, replace `readingLanguages: { value: Object.freeze(JSON.parse(h.readingLanguages())) },` with `readingLanguages: { get: () => Object.freeze(JSON.parse(h.readingLanguages())) },`. `h` is already in the closure.
   - Add `private class CallLanguages(val default: List<String>) { @Volatile var current: List<String>? = null; fun now(): List<String> = current ?: default }`.
   - In `load()`, create `val languages = CallLanguages(filter.readingLanguages)`. Change the host function to `function("readingLanguages") { lenientJson.encodeToString(languages.now()) }`, then pass `languages` to the private constructor as a new parameter.
   - `call(fn, vararg args, languages: List<String>? = null)`:
     - set `this.languages.current = languages` before `js.evaluate`, and reset it to `null` in a `finally`;
     - decode with `filteredBy(if (languages == null) filter else filter.copy(readingLanguages = languages))`.
   - `series(id: String, languages: List<String>? = null)` and `section(seriesId, sectionId, cursor = null, languages: List<String>? = null)` pass `languages = languages` to `call`.
   - Add a `// why:` comment on the getter: a refresh runs every followed series of a source through one runtime, so the list has to be read per call.
3. **`ChannelCacheDao.kt`**: add `@Query("DELETE FROM channel_cache WHERE source = :source AND creatorId = :creatorId AND `key` LIKE 'season:%'") public suspend fun deleteSections(source: String, creatorId: String)`. Section rows use key `season:<id>` (`SourceCache.kt` `CacheEntry.section`). This is a query only, so no schema change.
4. **New `library/WorkLanguages.kt`**:
   ```kotlin
   /** The tags calls for this work ask for (ADR 0089); null when the work has no pick and lists no languages, so the runtime's global list applies. [seriesLanguages]: the work's languages when the caller has the series, else read from the cached series. */
   public suspend fun Library.workLanguages(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>?
   /** Saves [tags] as the work's pick (empty: back to the default) and drops its cached section pages, which were filtered by the old list. */
   public suspend fun Library.pickWorkLanguages(source: String, seriesId: String, tags: List<String>)
   ```
   - The global list is `readingLanguagesFor(prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag())`, the same call `Repos.kt` makes.
   - The cached series is `read(CacheEntry.series(source, seriesId))?.value?.languages`.
   - `pickWorkLanguages` does `set(workLanguagesPref(...), tags.joinToString(","))`, then `db.channelCache().deleteSections(source, seriesId)`. It is more than a forward, so `PrefTest.noFunctionOnlyForwardsToAPublicPref` passes.
5. **`Series.kt`**: pass the list everywhere a runtime is called for one work.
   - `seriesInfo`: `callSource(source) { it.series(seriesId, workLanguages(source, seriesId, cached?.value?.languages)) }`. Compute the list before `callSource`, since the lambda is inline but should stay simple.
   - `sectionEntries`: `it.section(seriesId, sectionId, cursor, workLanguages(source, seriesId))`.
   - `seriesFeed`: `rt.series(sub.creatorId, workLanguages(sub.source, sub.creatorId))` and `rt.section(series.id, section.id, languages = workLanguages(sub.source, series.id, series.languages))`.
   - Then run `rg -n '\.(series|section)\(' core/src/commonMain desktopApp androidApp harness` and confirm no other runtime call for one work is left. `SectionWalk`, `download/Manager.kt` and `MediaLinkPage.kt` go through `sectionEntries`/`seriesInfo`.
6. **`PrefRegistry.kt`**:
   - add `"ContentFilterKt.workLanguagesPref"` to `CoreFamilies`;
   - add `workLanguagesPref(SAMPLE_ID, SAMPLE_ID)` to `AllPrefs` next to `ReadingLanguagesPref`;
   - if a test asks for a sample in `testing/src/jvmMain/kotlin/ModulePrefs.kt`, add `workLanguagesPref(SAMPLE_ID, SAMPLE_ID).key to "pt-br,en"`.
7. **Tests**: new `WorkLanguagesTest.kt`. Copy the library setup from `ComicTest.kt` (`library()` installs a bundle).
   - Pure rule, with global `["pt","en"]`:
     - works `["ja","en","pt-br"]` with an empty pick give `["pt-br","en"]`;
     - work `["ja","ko"]` gives `["ja"]`;
     - a work with no languages gives the global list;
     - pick `"ja"` gives `["ja"]`;
     - a pick naming a tag the work no longer lists falls back to the default.
   - Runtime: the bundle's `section` returns chapters `{language:"ja"}`, `{language:"en"}` and `{language:"pt-br"}`, plus one whose id is `readingLanguages.join(",")`. Load with `ContentFilter(readingLanguages = listOf("en"))`.
     - `section("w","s", languages = listOf("pt-br"))` keeps the pt-br chapter, and the echo id is `pt-br`.
     - A following `search` echoes `en`, which shows the override is reset.
   - Library:
     - after `pickWorkLanguages(SOURCE, "cm", listOf("ja"))`, `sectionEntries` lists only ja entries and the pref holds `"ja"`;
     - a cached section row written before the pick is gone (`cachedSectionEntries` returns null);
     - `pickWorkLanguages(..., emptyList())` stores `""`.
   - `ApiV28Test.extensionsReadReadingLanguagesAndAllowedRatings` must still pass unchanged.
8. **ADR `docs/adr/0089-per-work-reading-languages.md`**: before naming it, check `ls docs/adr` and take the next free number if 0089 is taken (0088 is used twice on other branches).
   - Status line: `Status: accepted, 2026-11-25. Issue #194. Extends [0075](0075-content-languages-and-age-ratings.md).`
   - Context: 0075 left a per-work language as a follow-up, and a work in a language the user doesn't read showed no chapters.
   - Decision:
     - the setting key, its scope and the effective-list rule;
     - every per-work call (series, section, refresh feed, downloads, reader walk, media link) sends the list as `readingLanguages`, and the host filter applies the same list;
     - the global is read per call: an extension that reads it inside a call sees the work's list, while one that saved it at load time gets the global list and the host still filters;
     - a picker on the series page, hidden below 2 languages, with "Use default";
     - a changed pick drops the work's cached sections;
     - flags are bundled flag-icons vectors (MIT), not emoji, because Windows has no flag emoji. Include the language→country map (copy the grill's Q5 list). A tag's own region wins, and an unknown tag gets a generic language icon. Flags show in the picker, the chapter row and Settings;
     - duplicate chapters from several groups stay side by side, each with flag and group.
   - Alternatives:
     - a column on `tracked`: only tracked works could have a pick;
     - one runtime per work during refresh: costs a QuickJS start per series;
     - emoji flags.
   - Consequences:
     - no API or `minApi` bump;
     - tyba-extensions should read `readingLanguages` inside calls;
     - the pick syncs and travels in the Settings backup section;
     - one-per-number by language order may come later.
9. **`docs/PRD.md` line 34**: add "; a work can override them from its page ([ADR 0089](adr/0089-per-work-reading-languages.md))".

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*WorkLanguagesTest*' --tests '*ApiV28Test*' --tests '*PrefTest*' --tests '*ComicTest*' --tests '*SeriesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*UiPrefsTest*'
grep -q 'fun workLanguagesPref' core/src/commonMain/kotlin/extension/ContentFilter.kt
grep -q 'fun Library.pickWorkLanguages' core/src/commonMain/kotlin/library/WorkLanguages.kt
grep -q 'readingLanguages: { get:' core/src/commonMain/kotlin/extension/Runtime.kt
test -f docs/adr/0089-per-work-reading-languages.md
grep -q '0089-per-work-reading-languages' docs/PRD.md
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- Two calls running at the same time on one runtime could see each other's override, because the JS awaits between host calls. Today the per-work calls run alone: `callSource` opens a runtime per call and refresh runs its items in order. Put this in a `// why:` comment.
- An extension that reads `readingLanguages` once at load time ignores the pick. The host filter still hides the other languages, but the source is asked for the wrong ones. The ADR says so.
- The default fallback changes what a work with no overlapping language shows: its first language instead of nothing. This is intended (grill Q3).
