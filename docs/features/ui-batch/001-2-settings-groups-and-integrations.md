---
id: 001.2
title: "Settings: group categories; Trackers and YouTube extras as separate third-party integrations (#393)"
wave: 001
depends_on: []
---

## Goal

The top-level Settings list is grouped under the headers Watching, Reading, Library, Third-party integrations, Devices and App (About keeps no header). Today's single "Third-party integrations" category is split into two categories under the Third-party integrations header: **Trackers** (AniList, MyAnimeList) and **YouTube extras** (SponsorBlock, DeArrow, Return YouTube Dislike). Settings search and deep links still find and open every row. Issue #393; decisions in `docs/features/ui-batch/grill.md` (3 and 4).

## Scope

In scope: the `CategoryGroup` and `SettingsCategory` enums and the `SettingsSection` → category mapping in `SettingsScreen.kt`; splitting `IntegrationsSettings` into two category pages; strings in every locale (`values`, `values-pt`, `values-zh`); tests; the docs and tools that name the old category.

Not in scope (grill decision 3): no intro/outro-skip category; #394 adds it when AniSkip lands. No empty category. No change to what any row does, to pref keys or to `Setting` ids (ids are `"${section.name}/${title.key}"` in `Setting.kt`; every `SettingsSection` keeps its name, so ids, search and deep links stay stable).

### Placement of the categories (decided here)

`CategoryGroup` entries, in this order, each with the categories in this order (the order of `SettingsCategory.entries` must follow it, as `SettingsGroupsTest.categoriesAreListedGroupByGroup` requires):

| Group (header) | Categories |
|---|---|
| WATCHING "Watching" | PLAYBACK, DISTRACTIONS |
| READING "Reading" | READER |
| LIBRARY "Library" | DATA, DOWNLOADS, UPDATES, EXTENSIONS |
| INTEGRATIONS "Third-party integrations" | TRACKERS, YOUTUBE |
| DEVICES "Devices" | DEVICES |
| APP "App" | LANGUAGE, APPEARANCE, ACCESSIBILITY, DATA_SAVER, PRIVACY, SHORTCUTS (desktop only) |
| ABOUT (no header) | ABOUT |

Why: Language holds the app language first and also audio, captions, titles and reading languages for every kind of media, so it belongs to the app, not to one activity; Privacy holds the app lock, search privacy and the network (WireGuard) settings; Devices (pairing, sync) is its own group as the grill asks. Every one of today's 16 categories is placed (INTEGRATIONS becomes TRACKERS + YOUTUBE).

Sections: `SPONSORBLOCK`, `DEARROW`, `RYD` move to `SettingsCategory.YOUTUBE` (in that order); `TRACKERS` moves to `SettingsCategory.TRACKERS`. Remove `SettingsCategory.INTEGRATIONS`.

## Files

- `sharedUI/src/commonMain/kotlin/SettingsScreen.kt` (`CategoryGroup`, `SettingsCategory`, `SettingsSection`, `CategoryContent`, imports)
- `sharedUI/src/commonMain/kotlin/IntegrationsSettings.kt` (split into `YouTubeExtrasSettings` and the tracker page)
- `sharedUI/src/commonMain/kotlin/TrackerSettings.kt` (a `TrackerSettings(library, shown)` page wrapping `TrackerRows`, if it is cleaner there than in `IntegrationsSettings.kt`)
- `sharedUI/src/commonMain/composeResources/values/strings.xml`, `values-pt/strings.xml`, `values-zh/strings.xml` (group headers next to `settings_group_*`)
- `sharedUI/src/commonMain/composeResources/values/strings_integrations.xml`, `values-pt/strings_integrations.xml`, `values-zh/strings_integrations.xml`
- `sharedUI/src/commonMain/composeResources/values/strings_trackers.xml`, `values-pt/strings_trackers.xml`, `values-zh/strings_trackers.xml`
- `sharedUI/src/jvmTest/kotlin/SettingsGroupsTest.kt`
- `sharedUI/src/jvmTest/kotlin/SettingsSearchScreenTest.kt` (a test that a moved row opens its new category)
- `sharedUI/src/jvmTest/kotlin/TrackerSettingsTest.kt` (only if it refers to the old category)
- `desktopApp/src/test/kotlin/shots/UiShots.kt` (the `settings("Third-party integrations")` calls)
- `docs/navigation.md` (the Settings paragraph lists categories)
- `.claude/skills/verify-tyba/features/settings.md` (line 3 lists categories)

## Steps

1. Strings (English, with real Portuguese and Chinese translations in `values-pt` and `values-zh`; English as placeholder only if a translation is truly unclear, following repo practice):
   - In each `strings.xml` next to `settings_group_watching`: add `settings_group_reading` (Reading / Leitura / 阅读), `settings_group_integrations` (Third-party integrations / Integrações de terceiros / 第三方集成), `settings_group_devices` (Devices / Dispositivos / 设备).
   - In each `strings_integrations.xml`: replace `integrations_title` with `youtube_extras_title` (YouTube extras / Extras do YouTube / YouTube 附加功能) and `settings_integrations_hint` with `settings_youtube_extras_hint` (keep today's text: "SponsorBlock, DeArrow and Return YouTube Dislike, off until you turn them on", and the existing translations). Remove the old two keys from every locale (no unused strings).
   - In each `strings_trackers.xml`: add `settings_trackers_hint` (AniList and MyAnimeList / AniList e MyAnimeList / AniList 和 MyAnimeList). `trackers_title` (Trackers) is the category title.
2. `SettingsScreen.kt`:
   - `CategoryGroup`: `WATCHING, READING, LIBRARY, INTEGRATIONS, DEVICES, APP, ABOUT` with the titles above (`ABOUT(null)` stays).
   - `SettingsCategory`: reorder and regroup as in the table. Replace `INTEGRATIONS` by `TRACKERS(Icons.Default.<an icon>, Res.string.trackers_title, Res.string.settings_trackers_hint, CategoryGroup.INTEGRATIONS)` and `YOUTUBE(Icons.Default.Hub or another, Res.string.youtube_extras_title, Res.string.settings_youtube_extras_hint, CategoryGroup.INTEGRATIONS)`. Pick Material icons already available in `material-icons-extended` (for example `Icons.Default.Insights` or `Icons.AutoMirrored.Filled.TrendingUp` for Trackers, `Icons.Default.SmartDisplay` for YouTube extras); check the icon compiles.
   - `SettingsSection`: `SPONSORBLOCK`, `DEARROW`, `RYD` → `SettingsCategory.YOUTUBE`; `TRACKERS` → `SettingsCategory.TRACKERS`. Keep the section entry order (the first section of a category is the page that opens with it).
   - `CategoryContent`: `SettingsCategory.YOUTUBE -> YouTubeExtrasSettings(library, shown)`, `SettingsCategory.TRACKERS -> TrackerSettings(library, shown)`.
   - Update the `why:` comment above `CategoryGroup`/`SettingsCategory` if it names the old grouping.
3. `IntegrationsSettings.kt`: rename `IntegrationsSettings` to `YouTubeExtrasSettings` (rename the file to `YouTubeExtrasSettings.kt` with `git mv` if you rename, and keep it the only owner of SponsorBlock/DeArrow/RYD rows), drop its `Section(SettingsSection.TRACKERS, ...)`. The `integrations_privacy` note stays at the top of the YouTube extras page. Add `TrackerSettings(library: Library, shown: SettingsSection?)` (in `TrackerSettings.kt`) that renders `Section(SettingsSection.TRACKERS, shown) { TrackerRows(library) }`. A category with one section shows no section header (`Section()` handles that already).
4. Grep the whole tree for `SettingsCategory.INTEGRATIONS`, `IntegrationsSettings`, `integrations_title`, `settings_integrations_hint` and `"Third-party integrations"` and fix every hit (Kotlin in `sharedUI`, `androidApp`, `desktopApp`; `UiShots.kt` should open `settings("YouTube extras")`; add a `shot("settings-trackers") { settings("Trackers") }` only if trivial).
5. Tests (no mocks; follow `docs/testing.md`):
   - `SettingsGroupsTest.groupsHoldTheirCategoriesInTheOrderOfTheSpec`: the new map of the table above. Keep `categoriesAreListedGroupByGroup`.
   - Add to `SettingsGroupsTest`: `SettingsCategory.TRACKERS.sections == listOf(SettingsSection.TRACKERS)` and `SettingsCategory.YOUTUBE.sections == listOf(SPONSORBLOCK, DEARROW, RYD)`.
   - A UI test (in `SettingsSearchScreenTest`, using its `search(...)` helper with a query such as "AniList"): picking the AniList result calls `onSection(SettingsSection.TRACKERS)`; and one for "DeArrow" lands on `SettingsSection.DEARROW`. Also a UI test that the overview on a compact window shows the headers "Reading", "Third-party integrations" and "Devices" and the category rows "Trackers" and "YouTube extras" (render `SettingsScreen(library, null, {}, null)` inside `TestHost`, as the existing settings screen tests do; scroll with `performScrollToNode` if needed).
   - Run `SettingsSearchTest` too (its `everySectionHasSettings`, `everySettingHasItsStringsInEveryLanguageFile` and `everySettingIsFoundByItsOwnTitle` cover the moved rows).
6. Docs: in `docs/navigation.md` (Settings paragraph) and `.claude/skills/verify-tyba/features/settings.md` (line 3), describe the present grouping: the group headers and their categories, Trackers and YouTube extras under Third-party integrations. Do not mention intro skip.
7. `tyba-gradle spotlessApply`; commit per step (`feat(settings): group the categories under headers`, `feat(settings): split trackers and YouTube extras`, `docs: settings groups`). The implementer's final commit ends with `Closes #393`.

## Acceptance

```sh
tyba-gradle :sharedUI:jvmTest --tests '*SettingsGroupsTest' --tests '*SettingsSearchScreenTest' --tests '*SettingsSearchTest' --tests '*TrackerSettingsTest' --tests '*SettingsListDetailTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
tyba-gradle :desktopApp:compileTestKotlin
! grep -rn "SettingsCategory.INTEGRATIONS\|integrations_title\|settings_integrations_hint" sharedUI/src androidApp/src desktopApp/src
```

## Risks

- `ChoiceRow` and the other row composables also live in `SettingsScreen.kt`; plan 002.1 (#390) edits `ChoiceRow` after this merges. Do not touch `ChoiceRow`/`ChoiceDialog` here.
- `Navigator.openSettings(category)` callers (`App.kt`, `FeedScreen.kt`, `BrowseScreen.kt`, `SubscriptionsScreen.kt`, `UpdatesSettings.kt`) do not name INTEGRATIONS today; keep it that way.
- Android Lint flags unused resources; make sure the removed keys are gone from every locale and the new ones are used.
- Screenshot goldens do not cover Settings (Feed, Library, Browse, Subscriptions only); `ScreensSemanticsTest` may list Settings categories by text: if it fails, update it to the new names.
- `desktopApp:compileTestKotlin` uses `ANDROID_HOME` (set by `tyba-gradle`).
