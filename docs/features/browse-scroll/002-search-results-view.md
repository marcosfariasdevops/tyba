---
id: 002.1
title: Search results get a View switch (list or cards), a Hide subscribed toggle, and the global search icon on Search everywhere
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Issue #248 items 2, 3 and 4.
- **List or cards**: search results are always a list (`gridLayout(FeedDensity.LIST, env.width)` in `SearchResults`). Add a layout screen `LayoutScreen.SEARCH` and the same View button (`ViewAction`) the other screens have, in the results header; the results read its `FeedDensity`.
- **Hide subscribed**: a synced setting `HideSubscribedInSearchPref` (default off) with a filter chip in the results header. When on, subscribed channels leave the channel strip and rows whose creator is subscribed leave the results.
- **Search everywhere** gets the global search icon (`Icons.Default.TravelExplore`, the one the Feed uses to search sources) in the results header and in the no-results empty state.

## Scope
In: `LayoutScreen.SEARCH` and its Settings → Appearance → Layout row, the pref and its pure filters, the header changes in `SearchResults`, the icon on the empty state's button, tests.
Not in: the tail of the results grid (`pagedTail`, added by 001.2; keep it, but its `before` count must follow the rows actually shown after filtering), the "See all" page (`BrowseResultsScreen` keeps the Browse layout), the channel strip's scrolling frame (001.1 wrapped its `LazyRow` in `HorizontalScrollFrame`; keep that).

## Files
- `sharedLogic/src/commonMain/kotlin/library/FeedDensity.kt`
- `sharedLogic/src/commonTest/kotlin/library/FeedDensityTest.kt`
- `sharedUI/src/commonMain/kotlin/AppearanceSettings.kt`
- `sharedUI/src/commonMain/kotlin/SettingsCatalogue.kt`
- `sharedUI/src/commonMain/kotlin/SearchChannels.kt`
- `sharedUI/src/commonMain/kotlin/BrowseResults.kt`
- `sharedUI/src/commonMain/kotlin/Components.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_appearance.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_appearance.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_appearance.xml`
- `sharedUI/src/commonMain/composeResources/values/strings_search_channels.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_search_channels.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_search_channels.xml`
- `sharedUI/src/jvmTest/kotlin/SearchChannelsTest.kt`
- `sharedUI/src/jvmTest/kotlin/UiPrefsTest.kt`

## Steps
Context: read `AGENTS.md` (settings only through `pref`, `set` or `rememberPref` on the `Pref`; never a function that only forwards to a public `Pref`, `PrefTest.noFunctionOnlyForwardsToAPublicPref` fails on one), `sharedLogic/src/commonMain/kotlin/library/FeedDensity.kt` (`LayoutScreen`), `sharedUI/src/commonMain/kotlin/Media.kt` (`ViewAction`, `gridLayout`), `sharedUI/src/commonMain/kotlin/BrowseResults.kt` (`SearchResults`), `sharedUI/src/commonMain/kotlin/SearchChannels.kt` (`searchChannels`, `ChannelStrip`), `sharedUI/src/commonMain/kotlin/BrowseScreen.kt` (`SourcedEntry`, `sourcedItems`: a card in grid mode already works), `sharedUI/src/commonMain/kotlin/AppearanceSettings.kt` (`catalogueEntry`), `SettingsCatalogue.kt` (`appearanceScreenSeries` entry: the pattern), `Components.kt` (`EmptyState`), `sharedUI/src/commonMain/kotlin/Prefs.kt` (`rememberPref`), `sharedLogic/.../library/Pref.kt` (`boolPref`, `PrefScope`), `sharedUI/src/jvmTest/kotlin/UiPrefsTest.kt`, `docs/adr/0052-one-view-button-one-search-bar.md`, `docs/adr/0060-subscriptions-full-width-view-icon.md`. Comment style: KDoc on declarations; inline comments only `// why: <reason>`. UI text from string resources only, in `values`, `values-pt` and `values-zh`. Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step; messages end with `Refs #248`.

1. `LayoutScreen.SEARCH("device.search.density", FeedDensity.LIST)` after `SERIES` in `FeedDensity.kt` (default LIST keeps today's look; no `fallback`). `FeedDensityTest`: assert `LayoutScreen.SEARCH.default == FeedDensity.LIST` and that the setting keys stay distinct (the existing test over `entries` already covers distinctness; extend if needed). The prefs registry (`LayoutScreen.entries.map { it.pref }` in `PrefRegistry.kt`) picks the new entry up by itself.
2. Settings row: string `appearance_screen_search` ("Search results" / pt "Resultados da pesquisa" / zh "搜索结果") in the three `strings_appearance.xml`; `SettingsCatalogue.kt`: `val appearanceScreenSearch = add(SettingsSection.LAYOUT, Res.string.appearance_screen_search, searchOnly = Res.string.appearance_layout_hint)` right after `appearanceScreenSeries`; `AppearanceSettings.kt` `catalogueEntry`: `LayoutScreen.SEARCH -> Setting.appearanceScreenSearch`.
3. `SearchChannels.kt`:
   ```kotlin
   /** Hide subscribed channels in search: off shows them, as before. */
   internal val HideSubscribedInSearchPref: Pref<Boolean> = boolPref("search.hideSubscribed", PrefScope.SYNCED, false)

   /** [items] without the rows whose creator is one of [subs] (same source and creator id). Rows without a creator stay. */
   internal fun withoutSubscribed(items: List<SourcedItem>, subs: List<Subscription>): List<SourcedItem>
   ```
   `searchChannels` gains a last parameter `hideSubscribed: Boolean = false`: when true, matching subscriptions are not added and result creators that are subscribed are dropped. Register the pref in `UiPrefsTest` (`listOf(LanguagePref, StartSectionPref, HideSubscribedInSearchPref)`). Strings in the three `strings_search_channels.xml`: `search_hide_subscribed` ("Hide subscribed" / pt "Ocultar inscritos" / zh "隐藏已订阅").
4. `Components.kt` `EmptyState`: new parameter `actionIcon: ImageVector? = null`; when set, the button shows `Icon(actionIcon, null, Modifier.size(ButtonDefaults.IconSize))`, a `Spacer(Modifier.width(ButtonDefaults.IconSpacing))`, then the label. Other callers are unchanged.
5. `BrowseResults.kt` `SearchResults`:
   - `val library = LocalPlayerUi.current.library`; `val density by remember(library) { library.density(LayoutScreen.SEARCH) }.collectAsState(null)`; `val layout = gridLayout(density ?: LayoutScreen.SEARCH.default, env.width)`.
   - `val hide = rememberPref(library, HideSubscribedInSearchPref)`; `val list = st.results?.let { if (hide.value) withoutSubscribed(it, env.subs) else it }`; channels from `searchChannels(it, env.subs, st.searched, keys, hide.value)`. The head's count and the groups use this filtered `list`. `NO_RESULTS` still follows the session's `view` (unfiltered); when the filter leaves nothing, show the header (with the chip, so it can be turned off) and no rows.
   - Header item (`key = "head"`): keep the "N results for “q” in …" text on its own line, then a `Row` (vertical centre, `padding(start = layout.inset, end = Spacing.sm)`): `FilterChip(hide.value, { hide.set(!hide.value) }, { Text(stringResource(Res.string.search_hide_subscribed)) }, leadingIcon = if selected Icons.Default.Check at FilterChipDefaults.IconSize)`, `Spacer(Modifier.weight(1f))`, the Search everywhere button when `canWiden`: `TextButton(widen) { Icon(Icons.Default.TravelExplore, null, Modifier.size(ButtonDefaults.IconSize)); Spacer(Modifier.width(ButtonDefaults.IconSpacing)); Text(...) }`, then `ViewAction(library, LayoutScreen.SEARCH, density, env.width)`.
   - Empty state: `EmptyState(Icons.Default.Search, ..., actionLabel = ..., onAction = widen, actionIcon = Icons.Default.TravelExplore)` when `canWiden`.
   - The `pagedTail(...)` call from 001.2 stays; recompute its `before` from the rows actually emitted (filtered list, `rowsPerSource`).
6. `SearchChannelsTest.kt` (pure, no compose needed): `withoutSubscribed` drops a subscribed creator's rows and keeps other sources' rows with the same creator id and rows with no creator; `searchChannels(..., hideSubscribed = true)` lists no subscription and no subscribed result creator, while `false` keeps today's results (existing tests unchanged). Add one compose test (`runDesktopComposeUiTest(1000, 800)`, see `BrowseSearchTest.kt` for how a search results screen is set up with a test extension, or drive `SearchResults` directly with a hand-made `SearchState`) only if it stays small: toggling the "Hide subscribed" chip removes a subscribed creator's card.
7. Run the acceptance commands, fix, commit.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedLogic:jvmTest --tests '*FeedDensityTest*' --tests '*PrefTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedUI:jvmTest --tests '*SearchChannelsTest*' --tests '*UiPrefsTest*' --tests '*BrowseSearchTest*' --tests '*AppearanceSettingsTest*' --tests '*SettingsSearchTest*' --tests '*SettingsCataloguePrefTest*'
grep -q 'SEARCH("device.search.density", FeedDensity.LIST)' sharedLogic/src/commonMain/kotlin/library/FeedDensity.kt
grep -q 'HideSubscribedInSearchPref' sharedUI/src/jvmTest/kotlin/UiPrefsTest.kt
grep -q 'LayoutScreen.SEARCH' sharedUI/src/commonMain/kotlin/BrowseResults.kt
! grep -q 'gridLayout(FeedDensity.LIST' sharedUI/src/commonMain/kotlin/BrowseResults.kt
grep -q 'TravelExplore' sharedUI/src/commonMain/kotlin/BrowseResults.kt
grep -q 'search_hide_subscribed' sharedUI/src/commonMain/composeResources/values-zh/strings_search_channels.xml
sh scripts/check.sh
mstack check
```

## Risks
- `catalogueEntry` is an exhaustive `when` over `LayoutScreen`; the new entry fails compilation until mapped. Settings search tests may count Layout rows; update expectations rather than skip the row.
- The pref lives in `sharedUI` (a UI-only setting); `checkModulePrefs` in `UiPrefsTest` fails until it is listed there.
- Do not add a helper like `fun Library.hideSubscribed()` that only forwards to the pref; read it with `rememberPref`.
- Plan 003.1 does not touch these files; 002.2 runs beside you on `BrowseCatalogUi.kt` and `BrowseWhere.kt` only. Do not edit those.
