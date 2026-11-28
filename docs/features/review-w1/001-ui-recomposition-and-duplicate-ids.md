---
id: 001.7
title: "UI: no app-wide recomposition on download progress or position ticks; duplicate extension ids cannot crash a lazy list"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #375 (end the commit message with `Closes #375`):
1. `sharedUI/src/commonMain/kotlin/App.kt` (about lines 228-231) collects the full downloads list at the root, so each progress write (every 500 ms) recomposes the whole app. Only the active count is used.
2. `App.kt` (about line 405) builds `BrandingContext(library, deArrow)` on every recomposition and provides it through a `staticCompositionLocalOf` (`Branding.kt:21`). A new instance each time invalidates the whole tree.
3. Duplicate item ids from an extension crash a LazyList or LazyGrid (duplicate keys) at `BrowseScreen.kt:416`, `BrowseCatalogUi.kt:301,307`, `SeriesScreen.kt:552`, `ChannelScreen.kt:447,477` and `player/MusicPlayer.kt:358,478`. `BrowseCatalog.fetchFirst` (`sharedLogic/.../library/BrowseCatalog.kt`, about line 277) has no `distinctBy`, while page 2+ has one (about line 411). The channel, series and up-next lists have the same gap on their first page.
4. `LibraryScreen.kt` (about line 254) calls `entries.indexOf(e)` per queue row, which is O(n²).
5. `sharedUI/src/commonMain/kotlin/DesktopShell.kt` `FloatingPlayer` (about line 249) reads the engine state at the card root and recomposes the card on every position tick.

## Scope
Dedupe where each list is published in sharedLogic, so every screen that shows it is safe:
- `BrowseCatalog.fetchFirst`
- `ChannelTabs.publish`: items, playlists and posts
- `SectionPage.items` in `SeriesSections.kt`
- `Distractions.upNext`: the player's related list

The UI screens with the keys stay unchanged. Out of scope: `Branding.kt` (only the call site changes) and the look of any screen (screenshot goldens must not change).

## Files
- `sharedUI/src/commonMain/kotlin/App.kt`
- `sharedUI/src/commonMain/kotlin/LibraryScreen.kt`
- `sharedUI/src/commonMain/kotlin/DesktopShell.kt`
- `sharedLogic/src/commonMain/kotlin/library/BrowseCatalog.kt`
- `sharedLogic/src/commonMain/kotlin/library/ChannelTabs.kt`
- `sharedLogic/src/commonMain/kotlin/library/SeriesSections.kt`
- `sharedLogic/src/commonMain/kotlin/library/Distractions.kt`
- `sharedLogic/src/commonTest/kotlin/library/BrowseCatalogTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/ChannelTabsTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/SeriesSectionsTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/DistractionsTest.kt`

## Steps
1. `App.kt`: replace the `downloads` collection and the `activeDownloads` count with `val activeDownloads by remember(player) { player.downloads.downloads().map { l -> l.count { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED } }.distinctUntilChanged() }.collectAsState(0)`. Check that `downloads` is used nowhere else in that function (`grep -n downloads App.kt`).
2. `App.kt`: `LocalBranding provides remember(library, deArrow) { BrandingContext(library, deArrow) }`. Hoist the `remember` out of the `CompositionLocalProvider` argument list into a `val` above it, so the call stays readable and composable-safe.
3. `BrowseCatalog.fetchFirst`: `page.items.map { SourcedItem(ext, it, sid) }.distinctBy { it.item.id }`, matching the page-2+ merge.
4. `ChannelTabs.publish`: `items`, `playlists` and `posts` of the published page each `distinctBy { it.id }` (the next-page merge at about line 170 already does this).
5. `SeriesSections.kt` `SectionPage.items`: `walk.items.map { it.toPlayItem(walk.source) }.distinctBy { it.itemId }`. The series LazyColumn keys on `itemId`.
6. `Distractions.upNext`: `detail?.related.orEmpty().distinctBy { it.id }.filterNot { ... }`.
7. `LibraryScreen.kt` queue rows: build `val indexOf = remember(entries) { entries.withIndex().associate { (i, e) -> e.id to i } }` once, and use `indexOf.getValue(e.id)` in `queueRows`. `itemsIndexed` alone is not enough, because `upNextRows` is a sublist with its own offset.
8. `DesktopShell.kt` `FloatingPlayer`: remove `val st by player.platform.engine.state.collectAsState()` from the root. Read what the card needs where it is used: collect `engine.state` through `remember { engine.state.map { <the fields the card shows except position> }.distinctUntilChanged() }`, and read the position only in the composable that draws progress (pass a `() -> Long` lambda or collect inside that child). Read the whole function first to find every `st.` use.
9. Tests (sharedLogic commonTest, with the fakes the files already use, such as `FakePaged` and test extensions):
   - `BrowseCatalogTest`: a source whose first page returns two items with the same id publishes one.
   - `ChannelTabsTest`: a first page with a duplicated item id and a duplicated post id publishes each once.
   - `SeriesSectionsTest`: a section walk with a duplicated entry gives `SectionPage.items` without the repeat.
   - `DistractionsTest`: `upNext` of a detail whose `related` repeats an id lists it once.
10. Run the UI tests that cover the touched screens. `./gradlew spotlessApply`, commit with `Closes #375`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.BrowseCatalogTest' --tests '*library.ChannelTabsTest' --tests '*library.SeriesSectionsTest' --tests '*library.DistractionsTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*FloatingPlayerMoveTest' --tests '*FloatingPlayerScrimTest' --tests '*LibraryPanesTest' --tests '*DownloadsRowTest'
```

## Risks
- Compose detekt rules (ADR 0108) flag a `remember` in the wrong place or an unstable lambda. Keep the reads in child composables.
- `distinctBy` keeps the first occurrence, which matches what the next-page merge does.
- If the card's progress UI lives in a shared composable used by `MiniPlayer` too, change only what `FloatingPlayer` passes. The mini-player is not in this plan.
