---
id: 002.2
title: Parts and episodes in the player - Parts/Episodes panel, "Part N of M", auto-advance, per-part resume and progress
wave: 002
depends_on: [001.1, 001.3]
---

## Goal
Grill 3. An item whose `detail` has `parts` (API 1.14.0) plays part by part: the player shows a "Parts" or "Episodes" panel (a side-panel tab on wide windows; on phones the panel already sits below the video) with the current part highlighted and each part's progress, the details read "Part 3 of 12" ("Episode 3 of 12"), playback continues to the next part, and the item stays one history/library item with per-part progress (stored by 001.3). Also: item playback passes the source id (`PlayItem.sourceId`, 001.1) to the runtime.

## Background (already merged)
- 001.1: `Detail.parts: List<Part>` (`id`, `title`, `durationSeconds?`, `thumbnail?`), `Detail.partsKind` (`PARTS`/`EPISODES`); in parts mode the host calls `streams(part.id)`, never `streams(item.id)`. `Library.openRuntime(extensionId, sourceId)`. `PlayItem.sourceId`. Fixture `fake-channel`: `detail("pt1")` has 3 parts (`pt1-1`..`pt1-3`), `detail("ep1")` 4 episodes.
- 001.3: `PartRef(id, index, count, kind)`, `Library.recordPartProgress`, `partProgress`, `observePartProgress`, `resumePart`, `resumePartPosition`; `HistoryEntry.partId/partIndex/partCount/partsKind`.

## Scope
In: `core/.../player/Controller.kt` and its tests; the player panel, details line and history row in `ui`; new strings.
Not in: downloads of parts items (they keep calling `streams(item.id)`, which the API asks to return the first part; note it in Risks), SponsorBlock segments for parts (none in parts mode), comments (002.3/003.1), subtitles (003.2).

## Files
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `ui/src/commonMain/kotlin/player/PartsPanel.kt` (new)
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/HistorySection.kt`
- `ui/src/commonMain/composeResources/values/strings_parts.xml`, `values-pt/strings_parts.xml`, `values-zh/strings_parts.xml` (new)
- `ui/src/jvmTest/kotlin/PartsTest.kt` (new)

## Steps
1. `Controller.kt`, `NowPlaying` gains `val partIndex: Int? = null` plus
   ```kotlin
   val parts: List<Part> get() = detail?.parts.orEmpty()
   val part: Part? get() = partIndex?.let { parts.getOrNull(it) }
   /** What streams and comments are asked for: the part's id in parts mode, else the item's. */
   val playId: String get() = part?.id ?: item.itemId
   ```
2. Loading (`start`):
   - Extension items open `library.openRuntime(item.source, item.sourceId)`; fetch `detail` first (still `runCatching`), then: parts non-empty -> index = requested index ?: index of `library.resumePart(item, parts.map { it.id })` ?: 0, and `streams(parts[index].id)`; else `streams(item.itemId)` as today.
   - Start position: parts mode -> `library.resumePartPosition(item, part.id)`; else `resumePosition(item)` as today.
   - Parts mode: no segments (`segments = emptyList()`); `MediaSource.title` is `"${item.title} · ${part.title}"` when there are 2+ parts (pass `item.copy(title = ...)` to `buildSource`).
   - Local (downloaded) items and RSS: unchanged, `partIndex` null.
   - Add an internal parameter so switching parts can reuse the loaded `Detail` instead of fetching it again.
3. Progress: one private helper used everywhere `recordProgress` is called today (pause, every 5 s, `saveProgress`, `Ended`): parts mode -> `recordPartProgress(np.item, PartRef(part.id, index, parts.size, kindName), pos, dur)` with `kindName` `"parts"`/`"episodes"`; else `recordProgress` as today.
4. Navigation:
   - `public fun playPart(index: Int)`: saves progress, then loads that part of the current item (same `NowPlaying.item`, reused detail, `push = false`).
   - `Ended`: loop -> replay as today; else record the part finished, then the next part if any, else `next()` (queue) as today.
   - `next()`: next part when there is one, else the queue. `previous()`: past 5 s -> seek 0; else the previous part when `partIndex > 0`; else today's behaviour.
   - `updateNavigation()`: `hasNext` also when a next part exists, `hasPrevious` also when `partIndex > 0` (the media notification's buttons).
5. `PartsPanel.kt`:
   - `internal fun partPosition(n: NowPlaying): Pair<Int, Int>?` -> (1-based index, count) when there are 2+ parts, else null.
   - `@Composable internal fun partLabel(n: NowPlaying): String?` -> "Part 3 of 12" / "Episode 3 of 12" (`parts_position` / `episodes_position`).
   - `@Composable internal fun PartsList(n: NowPlaying, progress: Map<String, PartProgress>, onPick: (Int) -> Unit, modifier: Modifier)`: a `LazyColumn` in `ChapterList`'s style (`SidePanel.kt`): thumbnail (`part.thumbnail ?: n.item.thumbnail`) with duration and a progress bar from `progress[part.id]`, a watched mark when finished, "N. title", the current part highlighted with `semantics { selected = true }`, `onClickLabel` from `a11y_part_play`; on first composition it scrolls to the current part.
6. `SidePanel.kt`: `PanelTab` becomes `CHAT, PARTS, CHAPTERS, UP_NEXT, QUEUE`; `panelTabs(chapters, related, queue, chat, parts: Boolean = false)` lists PARTS after CHAT; `shownTab` default order `CHAT, PARTS, QUEUE, UP_NEXT`; the segmented row draws PARTS only when the item has 2+ parts (like CHAT); label `player_parts` or `player_episodes` by `partsKind`, icon `Icons.AutoMirrored.Filled.List` or `Icons.Default.VideoLibrary`; content `PartsList(n, progress, player.controller::playPart, content)` with `progress` from `library.observePartProgress(n.item.source, n.item.itemId)`. Keep the edit small: other plans and branches change this file too.
7. `PlayerScreen.kt` `Details(...)`: under the title, when `partLabel(n)` is not null, one line `"<label> · <part title>"` (`bodyMedium`, `onSurfaceVariant`). Nothing else in this file.
8. `HistorySection.kt`: when `e.partCount != null && e.partCount >= 2`, the row's `meta` becomes `"<Part|Episode> N of M · <creator>"` (kind from `e.partsKind`, index `e.partIndex + 1`).
9. Strings (`strings_parts.xml` x3): `player_parts` Parts / Partes / 分P; `player_episodes` Episodes / Episódios / 剧集; `parts_position` "Part %1$d of %2$d" / "Parte %1$d de %2$d" / "第 %1$d P，共 %2$d P"; `episodes_position` "Episode %1$d of %2$d" / "Episódio %1$d de %2$d" / "第 %1$d 集，共 %2$d 集"; `a11y_part_play` "Play this part" / "Reproduzir esta parte" / "播放此分P".
10. Tests:
   - `ControllerTest` with a test extension (follow the file's existing extension-item test setup) whose `detail` has 3 parts and whose `streams(id)` returns a URL naming `id`: opening plays part 1 (`FakeEngine` got `.../p1`); `Ended` loads part 2 and records part 1 finished; `Ended` on the last part takes the queue; `next()`/`previous()` move between parts; reopening resumes the last part at its position; a plain item still calls `streams(itemId)`; `openRuntime` receives `PlayItem.sourceId` (a bundle with `sources` echoing its last argument into the stream URL).
   - `PartsTest` (`ui/src/jvmTest`): `panelTabs`/`shownTab` with PARTS, and `partPosition` for 0, 1 and 3 parts.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ControllerTest*' --tests '*HistoryTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm :android:assembleDebug
grep -q 'fun playPart' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'recordPartProgress' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'item.sourceId' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'PARTS' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'fun PartsList' ui/src/commonMain/kotlin/player/PartsPanel.kt
grep -q 'name="episodes_position"' ui/src/commonMain/composeResources/values-pt/strings_parts.xml
grep -q 'name="episodes_position"' ui/src/commonMain/composeResources/values-zh/strings_parts.xml
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PartsPanel.kt ui/src/commonMain/kotlin/player/SidePanel.kt
sh scripts/shots.sh 'player'
sh scripts/shots.sh 'player-tabs'
sh scripts/shots.sh 'player-tabs-chapters'
sh scripts/shots.sh 'player-chat'
```

## Risks
- Player UI is moving on other branches (`feat/ui-player` rewrites `PlayerScreen.kt`, moves the panel into `PlayerPanel.kt` and the controls into `Controls.kt`; `feat/pip` edits `PlayerScreen.kt`). Run `git merge dev` when you start and again before `mst finish`; if the panel moved, put the Parts tab into whatever panel dev has, keeping `PartsPanel.kt` as the one place with the parts UI.
- `start()` now fetches detail before streams, which serializes two calls for every extension item; keep it in one runtime (`rt.use { ... }`) so it costs one QuickJS start.
- Downloads of a parts item fetch `streams(item.id)` (the first part); whole-season downloads are out of scope.
- Fixture items `pt1`/`ep1` exist in `fake-channel`; there is no parts shot yet (003.1 adds it), so the `player-*` shots only prove nothing else broke.
