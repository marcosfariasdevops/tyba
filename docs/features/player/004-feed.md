---
id: 004.2
title: UI - feed opens the in-app player, thumbnails with watched marks, item menu; History tab wired
wave: 004
depends_on: [003.1, 003.4, 002.2, 002.3]
---

## Goal
Tapping a feed item opens the in-app player (grill §1); "Open in browser", "Add to queue" and "Play next" move to an item menu (grill §1, §4); feed rows get thumbnails with a progress bar and "Watched" when finished (grill §3); the History tab's tap resumes through the player.

## Scope
In: `FeedScreen.kt`, `strings_feed.xml`, one line in `App.kt` (pass `onPlay` to `LibraryScreen`).
Not in: the player screen (004.1), mini-player (004.3), changes to filters/refresh behaviour.

## Files
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_feed.xml`
- `ui/src/commonMain/kotlin/App.kt`

## Steps
Context (merged): 003.1 `LocalPlayerUi` / `PlayerUi.open(item)` (`ui/src/commonMain/kotlin/player/PlayerUi.kt`) and `App(library, player)`; 003.4 `LibraryScreen(library, onPlay: (PlayItem) -> Unit = {})`; 002.2 `Library.watched(): Flow<Map<String, HistoryEntry>>` keyed `"source/itemId"`; 002.3 `Library.enqueue(item)`, `Library.playNext(item)`; 001.1 `FeedItem.toPlayItem()`. Coil 3 `coil3.compose.AsyncImage`. Strings keys `feed_*`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `FeedScreen.kt`: `val player = LocalPlayerUi.current`; `val watched by remember { library.watched() }.collectAsState(emptyMap())`.
2. Row: `ListItem` with `leadingContent` = a 120×68 dp box: `AsyncImage(item.thumbnail, contentDescription = null, contentScale = ContentScale.Crop)` over a `surfaceVariant` placeholder, the duration as a small label bottom-end (existing `duration()` helper), and when `watched["${source}/${itemId}"]` has a position: a `LinearProgressIndicator(progress = { pos / dur })` along the bottom (full when finished). Supporting text: keep the existing line and append " · Watched" (`feed_watched`) when finished.
3. Click → `player.open(item.toPlayItem())` (replaces `openUri`). Trailing `IconButton(Icons.Default.MoreVert, feed_more)` → `DropdownMenu`: "Play next" (`library.playNext`), "Add to queue" (`library.enqueue`), "Open in browser" (`LocalUriHandler.current.openUri(item.url)` in `runCatching`). Launch suspend calls in the screen's `rememberCoroutineScope()`; show a snackbar "Added to queue" / "Playing next" on the existing `SnackbarHostState`.
4. `App.kt`: in the `Destination.Library` branch call `LibraryScreen(library, onPlay = player::open)`. Change nothing else in `App.kt`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/FeedScreen.kt
grep -q 'player.open(' ui/src/commonMain/kotlin/FeedScreen.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :android:assembleDebug
```

## Risks
- `Icons.Default.MoreVert` must be in `material-icons-core`; if not, use another core icon rather than adding the extended set.
- Thumbnail loading goes over the network from `:ui` (Coil + Ktor), outside the extension allowlist; thumbnails are plain image URLs the extension returned, the same trust as opening them in a browser.
