---
id: 003.1
title: Browse bar follows the scope - "source ✕" chip with inline sections for one source, "Sections" popup for 2+ or all; picking a section leaves search
wave: 003
depends_on: [002.1]
---

## Goal
Grill "Browse bar: sources and sections". Explore's own source picker (`SourceMenuChip`) goes away: Explore follows the search scope (002.1 already wired `rememberExplore` to it). With one source in scope the bar shows a "source ✕" chip (✕ resets the scope to all) followed by that source's section chips inline. With two or more sources, or all, one "Sections ▾" chip opens a popup with a header per source (icon and name) and that source's section chips. During a search no section shows as selected; picking a section leaves the search (002.1's `onLeaveSearch`), keeps the scope and shows that section's feed; picking from the popup sets the scope to that section's source.

## Scope
In: `ExplorePane.kt` bar UI (`ExploreBar`, `hasBar`, the chips and popup; remove `SourceMenuChip` and `SectionMenuChip`), `ExploreMenuTest.kt` rewritten for the new bar, strings in every locale.
Not in: `BrowseScreen.kt` (002.1 placed the bar during search and passes `searching`/`onLeaveSearch`; 003.2 edits BrowseScreen in this wave, so do not touch it), the scope state (`SearchScope.kt`, read only).

## Files
- `ui/src/commonMain/kotlin/ExplorePane.kt`
- `ui/src/jvmTest/kotlin/ExploreMenuTest.kt`
- `ui/src/commonMain/composeResources/{values,values-pt,values-zh}/strings_browse.xml` (only to drop strings this plan leaves unused)
- `ui/src/commonMain/composeResources/values/strings_explore_bar.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_explore_bar.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_explore_bar.xml` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` ("Browse bar: sources and sections"), `ui/src/commonMain/kotlin/ExplorePane.kt` (as left by 002.1: `rememberExplore(..., scope)`, `ExploreView`, `ExploreBar(view, icons, modifier, searching, onLeaveSearch)`, `SourceMenuChip`, `SectionMenuChip`, `feedSectionIcon`, `namedSections`), `ui/src/commonMain/kotlin/SearchScope.kt` (`SearchScope.picked`), `BrowseScreen.kt` (read only: how `ExploreBar` is called in the app bar `filters` slot on desktop/rail and under the field on phone), `Components.kt` (`ChipRow`), `ExtensionIcon.kt`, `ui/src/jvmTest/kotlin/ExploreMenuTest.kt`. Prototype for look only (globals and Portuguese literals must not be copied): `git diff origin/dev...proto/browse-playlists -- ui/src/commonMain/kotlin/ExplorePane.kt` (`ExploreBarItems`, `SectionsPopupChip`) and `rememberBelowAnchor` in `git show proto/browse-playlists:ui/src/commonMain/kotlin/ProtoSearchScope.kt`. UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `ExploreView`: replace `pickSource` with `resetScope: () -> Unit` (sets `scope.picked = emptySet()`); keep `pickSection(source, id)` (records the section, and with 2+ feedable sources sets the scope to that source, as 002.1 made it). `source` is the single source in scope, or `ALL_SOURCES` for 2+/all.
2. `hasBar`: true when (one source in scope and 2+ feedable sources exist: the ✕ chip is needed) or there is at least one named section to pick.
3. `ExploreBar(view, icons, modifier, searching, onLeaveSearch)`, in a `ChipRow`:
   - One source in scope (`view.source != ALL_SOURCES`): when 2+ feedable sources exist, a selected `FilterChip` with the source's `ExtensionIcon` leading, its name, and a trailing `Icons.Default.Close`; click = `view.resetScope()`; content description `explore_show_all_sources`. Then one `FilterChip` per named section of that source (leading `feedSectionIcon`), selected when `!searching && view.section?.id == sec.id`; click = `onLeaveSearch(); view.pickSection(source, sec.id)`.
   - 2+ sources or all: one `FilterChip` "Sections" (`explore_sections`, leading `Icons.Default.Schedule`, trailing `ArrowDropDown`, selected while open) that opens a `Popup` anchored below the chip (left edge, bottom + 4.dp, `focusable = true`, dismiss on outside click) holding a `Surface` (`shapes.large`, `surfaceContainerHighest`, shadow 8.dp, max 520.dp wide and 420.dp tall, vertical scroll, padding `Spacing.md`): per source with named sections a header `Row` (`ExtensionIcon` at `FilterChipDefaults.IconSize` + name in `labelLarge` `primary`) and a `FlowRow` of that source's section `FilterChip`s (not selected). Picking one closes the popup, calls `onLeaveSearch()` then `view.pickSection(e.key, sec.id)`.
   - Keep `explore_mix` only if still referenced; remove `SourceMenuChip`, `SectionMenuChip` and their now-unused imports and strings (`explore_section` stays if the test or another caller uses it; grep first).
4. Strings, new `strings_explore_bar.xml` in `values`, `values-pt`, `values-zh`:
   - `explore_sections`: "Sections" / "Seções" / "分区"
   - `explore_show_all_sources`: "Show all sources" / "Mostrar todas as fontes" / "显示全部来源"
5. `ExploreMenuTest.kt` (rewrite; build `ExploreView` directly as today):
   - one source in scope of two (`source = a.key`, sections of `a`): the chip "Alpha" and the inline "Gaming" chip exist; clicking "Gaming" calls `onLeaveSearch` then `pickSection(a.key, "a1")`; clicking the "Show all sources" node calls `resetScope`.
   - all (`ALL_SOURCES`, two sources): no inline section chips; clicking "Sections" shows headers "Alpha" and "Beta" and chips "Gaming", "News", "Sports"; clicking "News" records `b.key to "b1"` and `onLeaveSearch` was called.
   - `searching = true` with `section` = "a1" in the one-source view: the "Gaming" chip is not selected (`assertIsNotSelected`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ExploreMenuTest*' --tests '*StringResourcesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -q 'SourceMenuChip' ui/src/commonMain/kotlin/ExplorePane.kt
! grep -q 'pickSource' ui/src/commonMain/kotlin/ExplorePane.kt
for l in values values-pt values-zh; do grep -q 'name="explore_sections"' ui/src/commonMain/composeResources/$l/strings_explore_bar.xml || exit 1; done
```

## Risks
- `BrowseScreen.kt` is edited by 003.2 in this same wave: keep `ExploreBar`'s and `rememberExplore`'s signatures exactly as 002.1 left them so BrowseScreen needs no change.
- On desktop the bar shares the app bar row with the layout action; a long inline section list must scroll horizontally inside `ChipRow`, never wrap to a second row (grill: no lone rows).
