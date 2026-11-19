---
id: 001.4
title: Item status lookup (watched, progress, downloaded) read by MediaEntry
wave: 001
depends_on: []
---

## Goal
One core lookup answers "is this item watched, how far, is it downloaded" from the Library's flows. `MediaEntry` reads it itself, so every list shows the same badges for the same item (grill answer 5: Browse, Explore, Channel, remote playlist and playlist pages gain them), and Feed and History stop computing them.

## Scope
In scope:
- New `core/src/commonMain/kotlin/library/ItemStatus.kt`, one shared hot flow cached on `Library`.
- `ui/src/commonMain/kotlin/Media.kt`: `MediaEntry` reads the lookup and drops its `watched` and `downloaded` parameters. `progress` stays only as an explicit override: the Downloads page passes its byte progress through it; when it is null the watch progress from the lookup shows.
- `FeedScreen.kt` and `HistorySection.kt` stop computing watched/progress/downloaded.
- `watchProgress` moves from `Media.kt` to core.

Not in scope:
- `BrowseScreen.kt`, `ExplorePane.kt`, `ChannelScreen.kt`, `RemotePlaylistScreen.kt`, `PlaylistsSection.kt`, `DownloadsSection.kt`: they pass none of the dropped parameters, so they need no edit and get the badges through `MediaEntry`. Do not edit them (siblings 001.3 and wave 2 own some of them).
- `MediaCard` / `MediaRow` keep their `watched`, `downloaded`, `progress` parameters (`MediaSemanticsTest` calls them directly).
- In `FeedScreen.kt`, touch only the watched/download lines (around 122-125 and 215-221); the source-name and grouped-subscription lines belong to 002.3.

## Files
- `core/src/commonMain/kotlin/library/ItemStatus.kt` (new)
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonTest/kotlin/library/ItemStatusTest.kt` (new)
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/HistorySection.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `ItemStatus.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   /** What every list shows on an item: watched (finished), the watch progress bar, the downloaded badge. */
   public data class ItemStatus(val watched: Boolean = false, val progress: Float? = null, val downloaded: Boolean = false) {
       public companion object { public val NONE: ItemStatus = ItemStatus() }
   }

   /** 1f when finished; position/duration when both are known and position > 0; else null. */
   public fun watchProgress(finished: Boolean, positionMillis: Long, durationMillis: Long?): Float?

   /** One item's status; emits on change only. Backed by one shared lookup for the whole Library (history + downloads), so a list of cards runs two queries, not two per card. */
   public fun Library.itemStatus(source: String, itemId: String): Flow<ItemStatus>

   /** The current value of [itemStatus] without waiting (the first frame of a card). */
   public fun Library.itemStatusNow(source: String, itemId: String): ItemStatus
   ```
   Implementation: in `Library.kt` add `internal val itemStatuses: StateFlow<Map<String, ItemStatus>> by lazy { combine(db.history().observe(), db.downloads().observe()) { h, d -> ... }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap()) }` (keyed `"$source/$itemId"`, the same key as `downloadKey` and `watched()`; history gives `watched = finished` and `progress = watchProgress(...)`; a download row with status `DONE` gives `downloaded = true`). `itemStatus` maps that to `this[key] ?: ItemStatus.NONE` with `distinctUntilChanged()`. Keep `Library.watched()` (other callers may use it).
3. `Media.kt`: delete `watchProgress` (now core). In `MediaEntry`: remove the `watched` and `downloaded` parameters; document `progress` as "overrides the watch progress (the Downloads page's byte progress)"; read
   ```kotlin
   val library = LocalPlayerUi.current.library
   val status by remember(library, item.source, item.itemId) { library.itemStatus(item.source, item.itemId) }
       .collectAsState(library.itemStatusNow(item.source, item.itemId))
   ```
   and pass `watched = status.watched`, `downloaded = status.downloaded`, `progress = progress ?: status.progress` to `MediaRow` / `MediaCard`.
4. `FeedScreen.kt`: remove `watched`, `allDownloads`, `downloaded` and the `history` lookup per item; `MediaEntry(...)` loses `progress`, `watched`, `downloaded` arguments. Remove imports that become unused (`watched`, `DownloadStatus`, ...). `HistorySection.kt`: drop the `progress` and `watched` arguments.
5. Tests, new `core/src/commonTest/kotlin/library/ItemStatusTest.kt` (`testLibrary()`, `runTest`):
   - `noneForUnknownItem`.
   - `historyGivesWatchedAndProgress`: an unfinished row at 30 s of 60 s -> `progress == 0.5f`, `watched == false`; finished -> `watched`, `progress == 1f`; duration null -> progress null.
   - `doneDownloadIsDownloaded`: a `DONE` row -> `downloaded`; `QUEUED`, `FAILED`, `MISSING` -> not.
   - `updatesOnChange`: collect `itemStatus` while upserting history, then deleting it: emissions follow, no duplicate consecutive values.
   - `watchProgressTable`: the four branches.
6. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ItemStatusTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/library/ItemStatus.kt
! grep -n 'fun watchProgress' ui/src/commonMain/kotlin/Media.kt
! grep -nE 'watchProgress\(|downloads\.downloads\(\)|library\.watched\(\)' ui/src/commonMain/kotlin/FeedScreen.kt ui/src/commonMain/kotlin/HistorySection.kt
! grep -rnE 'MediaEntry\([^)]*(watched|downloaded) =' ui/src/commonMain/kotlin
```

## Risks
- `ui` and `desktop` tests that count "Watched" / "Downloaded" content descriptions on Browse or Channel may now see more of them; that is the intended change (grill answer 5). Update an assertion only when it counted the old, inconsistent badges.
- `WhileSubscribed(5_000)` on `Library.scope`: the test library's scope is `Dispatchers.Unconfined`; if a test hangs, collect with `backgroundScope` and `first { ... }`.
- `MediaEntry` now needs `LocalPlayerUi`; every screen already provides it (`TestHost` does too). A preview or test that renders `MediaEntry` without it fails loudly, which is preferable to a silent default.
