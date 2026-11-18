---
id: 002.2
title: Player side panel with tabs - Chapters, Up next (source suggestions, tap to play) and Queue
wave: 002
depends_on: [001.1]
---

## Goal
Grill feature 4 / Q3-Q5, UI side. The player's right panel (wide layout) becomes a tabbed panel: **Chapters**, **Up next** and **Queue**. On narrow layouts the same tabbed panel replaces the chapter list and the queue below the player. Up next lists `Detail.related` (added in 001.1, API 1.3.0): the source's suggestions for the item playing. Tapping one plays it; there is no autoplay of suggestions. Tabs with no content are hidden. Default tab: Queue when the queue is non-empty, else Up next.

## Scope
In: a new `SidePanel` composable with the three tabs, wiring it into `PlayerScreen` (wide and narrow), moving the chapter list out of `Details`, trimming the Queue panel's header, strings.
Not in: autoplay or "play next suggestion" at the end of an item (Q4: never), changes to the controller or queue logic in core, the extensions (tyba-extensions fills `related`), `PlayerActions.kt` (002.3), screenshots of the new tabs (003.1 adds them; this plan re-runs the existing player shots).

## Behaviour
- Tabs, in this order, each shown only when it has content: Chapters (`n.detail?.chapters` non-empty), Up next (`n.detail?.related` non-empty), Queue (queue entries non-empty).
- When none has content, show the Queue tab alone with its existing empty text (`queue_empty`), so the panel toggle still has something to show.
- Selected tab: the user's last pick while it is still visible; otherwise the default: Queue if visible, else Up next if visible, else Chapters (else Queue). The pick is `rememberSaveable` and survives item changes when that tab still exists.
- Chapters tab: the current chapter highlighted (as `Details` does today); tap seeks.
- Up next tab: one `MediaRow` per related item (`Item.toPlayItem(n.item.source)`), tap -> `controller.open(play)`. The row's overflow menu (add to queue, play next, like, ...) comes for free from `MediaRow`.
- Queue tab: today's `QueuePanel` (reorder, download, remove, Clear) minus its "Up next" title text, since the tab now names it.
- Wide (`maxWidth >= 840.dp`, not theater, panel open): the panel is the 360dp right column, full height. Otherwise (narrow, or theater): the panel sits below the details, height-capped (`heightIn(max = 480.dp)`), shown when the panel toggle is on. The toggle button keeps its place in the controls; its labels become "Show panel" / "Hide panel".

## Files
- `ui/src/commonMain/kotlin/player/SidePanel.kt` (new)
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/composeResources/values/strings_player.xml`

## Steps
Prerequisite: 001.1 on `dev` (`Detail.related` exists). Context: read `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (the `queue` lambda, the `when { fullscreen / wide && !theater && queueOpen / else }` layout, `Details` with its chapter list, `chapterAt`, `formatTime`), `ui/src/commonMain/kotlin/player/QueuePanel.kt`, `ui/src/commonMain/kotlin/Media.kt` (`MediaRow` signature), `core/src/commonMain/kotlin/library/Browse.kt` (`Item.toPlayItem(source)`), `core/src/commonMain/kotlin/library/Queue.kt` (`queue()` flow), `core/src/commonMain/kotlin/player/Controller.kt` (`NowPlaying.detail`, `open`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `SidePanel.kt` (new, package `io.gitlab.marcosfariasdev.tyba.ui.player`):
   ```kotlin
   internal enum class PanelTab { CHAPTERS, UP_NEXT, QUEUE }

   /** Visible tabs in display order; QUEUE alone when nothing has content. */
   internal fun panelTabs(chapters: Boolean, related: Boolean, queue: Boolean): List<PanelTab>
   /** The tab to show: [picked] while visible, else QUEUE if visible, else UP_NEXT, else the first. */
   internal fun shownTab(tabs: List<PanelTab>, picked: PanelTab?): PanelTab

   @Composable
   internal fun SidePanel(player: PlayerUi, n: NowPlaying, positionMillis: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier)
   ```
   - `SidePanel` collects `player.library.queue()` to know whether the queue is empty, computes the tabs, keeps `var picked by rememberSaveable { mutableStateOf<PanelTab?>(null) }`, and draws a `SecondaryTabRow(selectedTabIndex = tabs.indexOf(shown))` (Material 3) with a `Tab(selected, onClick = { picked = tab }, text = { Text(label) })` per tab, then the content in `Modifier.weight(1f, fill = false)`.
   - Labels: Chapters `player_chapters` (exists), Up next `queue_up_next` (exists, "Up next"), Queue `queue_title` (exists, "Queue").
   - Chapters content: a `LazyColumn` of the chapter rows moved from `Details` (time in a 64dp column, title, primary colour for the current chapter via `chapterAt(positionMillis, chapters)`, click -> `onSeek((c.startSeconds * 1000).toLong())`), horizontal padding 16dp.
   - Up next content: `LazyColumn` with `items(related, key = { it.id })`; `val play = remember(it, n.item.source) { it.toPlayItem(n.item.source) }`; `MediaRow(play, { player.controller.open(play) })`.
   - Queue content: `QueuePanel(player.library, onPlay = { scope.launch { player.library.removeFromQueue(it.id); player.controller.open(it.toPlayItem()) } })` (the exact `onPlay` that `PlayerScreen`'s `queue` lambda uses today).
2. `QueuePanel.kt`: remove the `Text(queue_up_next)` title from the header row and right-align the Clear button (`Arrangement.End`). Everything else stays.
3. `PlayerScreen.kt`:
   - Delete the `queue` lambda; use `SidePanel(player, n, es.positionMillis, controller::seekTo, m)` where it was used (only when `n != null`).
   - Wide branch: `SidePanel(..., Modifier.width(360.dp).fillMaxHeight())`.
   - Else branch: `if (queueOpen && n != null) SidePanel(..., Modifier.fillMaxWidth().heightIn(max = 480.dp))` below `Details`.
   - `Details`: delete the chapter list block (the "Chapters" title and rows); `chapterAt` stays (the controls use it). Keep the rest of `Details` unchanged.
   - Rename the local `queueOpen` to `panelOpen` (and the `Controls` parameter `queueOpen`/`onQueue` to `panelOpen`/`onPanel`) for clarity; the saved default stays `true`.
4. `strings_player.xml`: change the values of `player_queue_show` to "Show panel" and `player_queue_hide` to "Hide panel" (keep the keys). No other string changes are needed.
5. Re-run the existing player shots (`sh scripts/shots.sh 'player*'`). `player` and `player-queue` open an RSS item (no detail): the panel must show the Queue tab with the seeded queue. Optionally render a fake-channel item locally to see the tabs: `e.ui.open(PlayItem("fake-channel", "up1", ContentType.VIDEO, "Upload 1", "https://fake-channel.example.com/watch/up1", "fc-full", "Fake Channel"))` (its detail has 3 chapters and 6 related items since 001.1); do not commit `UiShots.kt` changes (003.1 owns that file).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
sh scripts/shots.sh 'player*'
test -f build/shots/desktop/player-queue.png
test -f build/shots/phone/player.png
grep -q 'fun SidePanel' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'SecondaryTabRow' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'related' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'SidePanel(' ui/src/commonMain/kotlin/player/PlayerScreen.kt
! grep -q 'player_chapters' ui/src/commonMain/kotlin/player/PlayerScreen.kt
! grep -q 'queue_up_next' ui/src/commonMain/kotlin/player/QueuePanel.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/SidePanel.kt ui/src/commonMain/kotlin/player/PlayerScreen.kt
git diff --quiet dev -- desktop/src/jvmTest/kotlin/shots/UiShots.kt
```

## Risks
- Nested scrolling: the narrow layout wraps everything in `verticalScroll`; every `LazyColumn` in the panel must sit under a bounded height (`heightIn(max = 480.dp)` on the panel, `weight(1f, fill = false)` on the content). Never put a `LazyColumn` directly inside the scrolling `Column` without that cap.
- Keep exactly one `VideoSurface` composed; the panel must not re-create the video.
- `PlayerActions.kt` is 002.3's file in this wave; `Media.kt` is 002.1's: only call `MediaRow`, do not edit it.
- Cross-repo: `related` is filled by the YouTube extension from the tyba-extensions batch `player-library-polish` (Piped `relatedStreams` and local `next` lockups); PeerTube leaves it empty, so its Up next tab is hidden. Related items carry the playing item's `source`, which is how they open in the same extension.
