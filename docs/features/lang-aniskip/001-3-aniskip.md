---
id: 001.3
title: AniSkip intro, outro and recap skipping for anime
wave: 001
depends_on: []
---

## Goal
Issue #394. A read-only, opt-in AniSkip integration that feeds opening, ending, mixed and recap times into the existing segment pipeline, so the per-category Skip/Ask/Ignore actions and the seek-bar colours apply. It gets its own category under Third-party integrations.

## Scope
**Settled facts (grill).**
- The API code is MIT (github.com/aniskip/aniskip-api). There is no published data licence, terms, rate limits or attribution requirement. The org ships its own third-party client (aniskip-jellyfin).
- Endpoint: `GET {server}/v2/skip-times/{malId}/{episodeNumber}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength={seconds}`.
- Response: `{found, results:[{interval:{startTime,endTime}, skipType, skipId, episodeLength}]}`. A 404 or `found:false` means no data.

**In scope.**
- Switch `integrations.aniskip.enabled` (default false) and server `integrations.aniskip.server` (default `https://api.aniskip.com`).
- MAL id resolution, in this order:
  - (a) the work's MyAnimeList tracker link;
  - (b) its AniList tracker link, resolved through AniList `Media(id){ idMal }` (one request, only when AniSkip is on, not stored);
  - (c) a media link containing the work that has a reference member `mal:<id>` or a member URL `https://myanimelist.net/anime/<id>`.

  No id means no request.
- Mapping: `op`, `mixed-op` → INTRO; `ed`, `mixed-ed` → OUTRO; `recap` → a new RECAP category.
- A new `SegmentCategory.RECAP` in extension-api, with an API bump to 1.32.0.
- A settings category ANISKIP in `CategoryGroup.INTEGRATIONS`, after YOUTUBE, with switch, server field, privacy note and the INTRO/OUTRO/RECAP action and colour rows.
- No network call while disabled.
- ADR 0118, which extends 0007, and a PRD line.

**Out of scope.** Submitting or voting. Do not edit `Language.kt`, `ContentFilter.kt`, `ContentLanguage.kt`, `Repos.kt`, `ExtensionPage.kt`, `PrefRegistry.kt` (enum entries are picked up by `IntegrationSwitch.entries` and `IntegrationServer.entries` already), any existing `strings_*.xml`, or `docs/adr/README.md` (plan 002.1).

## Files
- `extension-api/src/commonMain/kotlin/Api.kt` (`API_VERSION`, `SegmentCategory`)
- `sharedLogic/src/commonTest/kotlin/extension/ApiV28Test.kt`, `ApiV29Test.kt`, `ApiV30Test.kt`, `ApiV31Test.kt`, `ChatTest.kt` (version asserts), `ApiV32Test.kt` (new)
- `sharedLogic/src/commonMain/kotlin/integrations/Integrations.kt`
- `sharedLogic/src/commonMain/kotlin/integrations/AniSkip.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/AniListClient.kt` (`malId`)
- `sharedLogic/src/commonMain/kotlin/player/Segments.kt` (`fetchSegments`)
- `sharedLogic/src/commonTest/kotlin/integrations/AniSkipTest.kt` (new), `IntegrationsTest.kt`
- `sharedUI/src/commonMain/kotlin/player/SeekBar.kt` (`segmentColor`, `segmentLabel`)
- `sharedUI/src/commonMain/kotlin/SettingsScreen.kt` (`SettingsCategory`, `SettingsSection`, dispatch `when` near line 367)
- `sharedUI/src/commonMain/kotlin/Setting.kt` (catalogue entry)
- `sharedUI/src/commonMain/kotlin/YouTubeExtrasSettings.kt` (make `ServerField`/`SegmentRows` internal; `SegmentRows` takes categories)
- `sharedUI/src/commonMain/kotlin/AniSkipSettings.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_aniskip.xml`, `values-pt/…`, `values-zh/…` (new)
- `sharedUI/src/jvmTest/kotlin/SettingsGroupsTest.kt`, `sharedUI/src/jvmTest/kotlin/AniSkipSettingsTest.kt` (new)
- `docs/adr/0118-aniskip-read-only-opt-in.md` (new), `docs/adr/0007-third-party-integrations.md` (Status line), `docs/PRD.md` (skip-segments line near 67)

## Steps
1. **extension-api.**
   - Add `@SerialName("recap") RECAP` after FILLER in `SegmentCategory`, with KDoc "(API 1.32.0)".
   - Set `API_VERSION = "1.32.0"`.
   - In `ApiV28Test`–`ApiV31Test` and `ChatTest`: change `assertEquals("1.31.0", API_VERSION)` to `"1.32.0"` where present, and the "too new" `minApi = "1.32.0"` rejections to `"1.33.0"`. The last API bump (commit 5c572f2a) did exactly this.
   - Add `ApiV32Test`: the version is `1.32.0`, `requireLoadable(manifest(minApi = "1.32.0"))` passes, `1.33.0` is rejected, and an extension declaring `segments` that returns `{category:"recap"}` decodes to `SegmentCategory.RECAP`. Copy the helpers from `ApiV31Test`.
2. **`Integrations.kt`.**
   - Add `ANISKIP("integrations.aniskip.server", "https://api.aniskip.com")` to `IntegrationServer` and `ANISKIP("integrations.aniskip.enabled", false)` to `IntegrationSwitch`.
   - In `sponsorBlockSegments`, send only `SegmentCategory.entries.filter { it != SegmentCategory.RECAP }` (SponsorBlock has no recap category). In `IntegrationsTest`, assert that the request's `categories` parameter has no `recap`.
3. **`AniListClient.kt`.** Add `public suspend fun malId(anilistId: String): String?`. It calls `call(null, "query (\$id: Int) { Media(id: \$id, type: ANIME) { idMal } }", vars{id})` and returns `idMal` as a string, or null when it is absent or null, or when the id is not a number.
4. **`AniSkip.kt` (new, package `...sharedlogic.integrations`).**
   - Serializable private classes for the response; `ignoreUnknownKeys` Json as in `Integrations.kt`.
   - `internal fun parseAniSkip(body: String): List<Segment>`: `found == false` → empty. Map `skipType` with `op`/`mixed-op` → INTRO, `ed`/`mixed-ed` → OUTRO, `recap` → RECAP; drop other types and intervals with `endTime <= startTime`.
   - `internal suspend fun Library.malIdFor(source: String, seriesId: String): String?`:
     - (a) `trackerLinks(source, seriesId).first()[TrackerService.MAL]`;
     - (b) `[TrackerService.ANILIST]?.let { AniListClient(http).malId(it) }`, wrapped in try/catch: rethrow `CancellationException`, otherwise null, using `@Suppress("TooGenericExceptionCaught")` with a `why:`;
     - (c) `db.mediaLinks().membersFor(source, seriesId)` → distinct `linkId`s → `db.mediaLinks().members(id)` → the first member with `key.isReference` and `ExternalRef.parse(refId)?.scheme == "mal"` (use the id), or whose `url` matches `^https?://(?:www\.)?myanimelist\.net/anime/(\d+)`.
     - Keep (b) last, so (c) is tried without a network call: the order is (a), (c), (b). Document the order in KDoc.
   - `public suspend fun Library.aniSkipSegments(item: PlayItem): List<Segment>`:
     - return empty when the switch is off; check this first, before any read or request;
     - return empty when `item.type != ContentType.VIDEO`, or `item.entry` is null, or `entry.number` is null or not a whole number ≥ 1;
     - get `malIdFor(item.source, entry.seriesId)` and return empty when it is null;
     - `withTimeoutOrNull(10_000)` a GET to `$server/v2/skip-times/$mal/$episode` with repeated `types` parameters (`parameter("types", "op")` repeated, or `url.parameters.appendAll("types", listOf(...))`) and `episodeLength = item.durationSeconds ?: 0`;
     - on any failure or a 404 return empty, following `sponsorBlockSegments`' catch pattern with its `why:` comment.
5. **`Segments.kt`.** In `fetchSegments`, add `val aniSkip = async { aniSkipSegments(item) }` next to SponsorBlock and return `extensionSegments(item) + sponsorBlock.await() + aniSkip.await()`. Update the KDoc.
6. **`AniSkipTest` (new, `sharedLogic/src/commonTest/kotlin/integrations`).** Use `testLibrary(HttpClient(MockEngine { ... }))` as in `IntegrationsTest`; no mocking libraries.
   - Parse mapping: op, mixed-ed, recap, and an unknown type dropped.
   - Off means zero requests.
   - On, with a MAL tracker link (`linkTracker(TrackedWork(...), TrackerService.MAL, "21")`, or `setExternalId(LocalKeys.tracked(src, series), "mal", "21")`), sends path `/v2/skip-times/21/3` with the `types` and `episodeLength` parameters, and the segments come back.
   - An AniList link triggers one POST to the AniList endpoint, whose host the MockEngine routes, then the AniSkip GET.
   - A media-link reference member `mal:21` works with no AniList call.
   - No id means zero requests.
   - A non-whole episode number means zero requests.
   - A 404 gives empty.
   - `AniListClient` takes an `endpoint` parameter, but `malIdFor` constructs it with the default endpoint, so route by `req.url.host == "graphql.anilist.co"` in the MockEngine.
7. **`SeekBar.kt`.** Add `SegmentCategory.RECAP -> Color(0xFFFF7F50)` to `segmentColor` and `SegmentCategory.RECAP -> Res.string.segment_recap` to `segmentLabel`.
8. **Strings `strings_aniskip.xml` (new, three locales).** Keys:
   - `aniskip_title` = "AniSkip"
   - `settings_aniskip_hint` = "Intro and outro times for anime, off until you turn it on"
   - `aniskip_enable` = "Use AniSkip"
   - `aniskip_enable_hint` = "Crowd-sourced opening, ending and recap times for anime episodes"
   - `aniskip_privacy` = "When on, AniSkip gets the MyAnimeList id and episode number of each anime episode you play from a work linked to MyAnimeList or AniList. For an AniList link, AniList is asked for the MyAnimeList id first. Read only: nothing is submitted."
   - `segment_recap` = "Recap"

   Real pt/zh translations; no `\'`.
9. **Settings UI.**
   - `SettingsScreen.kt`:
     - add `ANISKIP(Icons.Default.SkipNext, Res.string.aniskip_title, Res.string.settings_aniskip_hint, CategoryGroup.INTEGRATIONS)` right after YOUTUBE (the entry order is the group order);
     - add `ANISKIP(SettingsCategory.ANISKIP, Res.string.aniskip_title)` to `SettingsSection` after RYD;
     - add `SettingsCategory.ANISKIP -> AniSkipSettings(library, shown)` to the dispatch `when`.
   - `Setting.kt`: add `val aniskipEnable = add(SettingsSection.ANISKIP, Res.string.aniskip_enable, Res.string.aniskip_enable_hint, pref = IntegrationSwitch.ANISKIP.pref)` next to `rydEnable`.
   - `YouTubeExtrasSettings.kt`: make `ServerField` internal. Change `SegmentRows` to `internal fun SegmentRows(library: Library, categories: List<SegmentCategory> = SegmentCategory.entries)`. The SponsorBlock page keeps calling it with all entries.
   - `AniSkipSettings.kt` (new): `@Composable internal fun AniSkipSettings(library: Library, shown: SettingsSection?)`. It shows:
     - `SettingNote(stringResource(Res.string.aniskip_privacy))`;
     - `Section(SettingsSection.ANISKIP, shown) { SwitchRow(Setting.aniskipEnable, library); ServerField(stringResource(Res.string.integrations_server), server, IntegrationServer.ANISKIP.default, enabled) { library.setIntegrationServer(IntegrationServer.ANISKIP, it) }; SettingNote(stringResource(Res.string.segments_categories_hint)); SegmentRows(library, listOf(INTRO, OUTRO, RECAP)) }`.

     Its name ends in "Settings", so rows must come from `Setting`, never from a resource title (Konsist rule `noSettingsFileWritesARowFromAResourceTitle`).
   - `SettingsGroupsTest`: INTEGRATIONS → `[TRACKERS, YOUTUBE, ANISKIP]`, plus `theAniSkipCategoryHoldsItsSection`.
   - `AniSkipSettingsTest` (new): renders the page; the switch toggles `IntegrationSwitch.ANISKIP.pref`; the server field rejects "not a url"; the Recap row is present.
10. **Docs.**
    - ADR `docs/adr/0118-aniskip-read-only-opt-in.md`: `# 0118: AniSkip is a read-only, opt-in integration`, `Status: accepted, 2026-11-29. Extends [0007](0007-third-party-integrations.md). Issue #394.` It records:
      - the licence facts above and the decision to ship without a published data licence (read only, off by default, configurable server);
      - the MAL id sources and their order, with AniList's `idMal` not stored, because a stored MAL link would be pushed (ADR 0097);
      - the category mapping and the new RECAP (API 1.32.0, not sent to SponsorBlock);
      - no request while disabled.
    - Append to 0007's Status line: ` Extended by [0118](0118-aniskip-read-only-opt-in.md): AniSkip.`
    - In `docs/PRD.md` line ~67, add AniSkip to the built-in segment providers with a link to ADR 0118.
    - Do not regenerate `docs/adr/README.md`.
11. Run `tyba-gradle spotlessApply`. Commit per step: `feat(extension-api): API 1.32.0 recap segment category`, `feat(integrations): AniSkip skip times for anime`, `feat(settings): AniSkip category`, `docs(adr): 0118 AniSkip`. The final commit message ends with `Closes #394`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*AniSkipTest' --tests '*IntegrationsTest' --tests '*SegmentsTest' --tests '*ApiV28Test' --tests '*ApiV29Test' --tests '*ApiV30Test' --tests '*ApiV31Test' --tests '*ApiV32Test' --tests '*ChatTest' --tests '*ManualTest'
tyba-gradle :sharedLogic:jvmTest --tests '*player.ControllerTest' --tests '*PlaybackSessionTest'
tyba-gradle :sharedUI:jvmTest --tests '*AniSkipSettingsTest' --tests '*SettingsGroupsTest' --tests '*SettingsSearchTest' --tests '*SettingsSearchScreenTest' --tests '*SettingsListDetailTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :extension-api:detekt :extension-api:detektMainJvm :extension-api:lint
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
test -f docs/adr/0118-aniskip-read-only-opt-in.md
grep -q '0118' docs/adr/0007-third-party-integrations.md
grep -q 'API_VERSION: String = "1.32.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'segment_recap' sharedUI/src/commonMain/composeResources/values-zh/strings_aniskip.xml
```

## Risks
- **The fuzz targets replay seeds in `jvmTest`.** Decoding `segments` results is extension input, so a new enum value must not break the manifest or result fuzzers. If a fuzz class decodes segments, add it to the first command; find it with `grep -rl Segment sharedLogic/src/jvmTest/kotlin/fuzz`.
- **`PlayItem.entry` must be set on the episode being played.** Items played from a series page carry it. Items without it (feed rows of a plain video) get no AniSkip lookup, which is correct.
- **`episodeLength=0`** is used when the duration is unknown. AniSkip then returns its stored times unscaled.
- **Konsist `modulesOnlyDependDownTheLayers`** checks modules, not packages, so `integrations` → `trackers` inside `sharedLogic` is fine. Do not import the UI.
- **Screenshot goldens** do not cover Settings. If `ScreensSemanticsTest` lists the settings categories by text, add AniSkip there.
- **Sibling files are off limits.** Plans 001.1 and 001.2 own `Language.kt`, `ContentFilter.kt`, `ContentLanguage.kt`, `Repos.kt`, `ExtensionPage.kt` and `PrefRegistry.kt`.
