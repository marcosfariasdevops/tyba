---
id: 004.2
title: Download in the item menus (feed, history, queue), "Downloaded" badge, one-time archive card on the feed
wave: 004
depends_on: [003.1]
---

## Goal
Grill §2: "Download" and "Download audio only" in the item menu of the feed and history, and a download button on queue rows. Grill §9: the feed shows a "Downloaded" badge. Grill §11: no onboarding screen; a one-time card on the feed on first run, "Archive what you watch?" with Turn on / Not now.

## Scope
In: `FeedScreen.kt`, `HistoryPane.kt`, `QueuePanel.kt`, one new strings file shared by the three.
Not in: the Downloads tab (004.1), the player button and subscription menu (004.3), settings (004.4). Live items get no download entries (grill §1).

## Files
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/HistoryPane.kt`
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/composeResources/values/strings_download_menu.xml`

## Steps
Context (merged before this wave): `LocalPlayerUi.current.downloads` is the `DownloadManager` (`core/src/commonMain/kotlin/download/Manager.kt`: `download(item, audioOnly)`, `downloads()`); `downloadKey`/`key` in `download/Metadata.kt`; `archiveCardDone()`, `setArchiveCardDone()`, `setArchiveEnabled()` in `download/DownloadSettings.kt`; `DownloadStatus.DONE`; `toPlayItem()` for `FeedItem`, `HistoryEntry`, `QueueEntry` (`library/PlayItem.kt`). Read the three UI files in full first; keep their structure. All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_download_menu.xml` (keys prefixed `dlmenu_`): `dlmenu_download` = `Download`, `dlmenu_download_audio` = `Download audio only`, `dlmenu_added` = `Added to downloads`, `dlmenu_badge` = `Downloaded`, `dlmenu_card_title` = `Archive what you watch?`, `dlmenu_card_body` = `Keep a copy of anything you watch for 30 seconds, up to 10 GB. You can change this in Settings › Downloads.`, `dlmenu_card_on` = `Turn on`, `dlmenu_card_later` = `Not now`.
2. `FeedScreen.kt`:
   - `val downloads = player.downloads` (it already reads `LocalPlayerUi.current`); `val done by remember { downloads.downloads() }.collectAsState(emptyList())` mapped to the set of keys with `status == DONE`.
   - Menu: after "Add to queue", when `item.type != ContentType.LIVE`, `dlmenu_download` and `dlmenu_download_audio` → `scope.launch { downloads.download(item.toPlayItem(), audioOnly = …); snackbar.showSnackbar(added) }`.
   - Supporting line: add `dlmenu_badge` (before the watched mark) when the item's key is in the done set.
   - Card: `val cardDone by library.archiveCardDone().collectAsState(true)` (initial true: no flash on start). When false, an `ElevatedCard` above the list (inside the column, under the chip rows) with `dlmenu_card_title` (titleMedium), `dlmenu_card_body`, and two `TextButton`s: Turn on → `scope.launch { library.setArchiveEnabled(true); library.setArchiveCardDone() }`; Not now → `scope.launch { library.setArchiveCardDone() }`.
3. `HistoryPane.kt` `HistoryRow`: read `LocalPlayerUi.current.downloads` (import `io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi`); after "Play next", when `e.type != ContentType.LIVE`, `dlmenu_download` and `dlmenu_download_audio` → `scope.launch { downloads.download(e.toPlayItem(), audioOnly = …) }`.
4. `QueuePanel.kt`: before the remove button of each row, an `IconButton({ scope.launch { downloads.download(e.toPlayItem()) } }, enabled = e.type != ContentType.LIVE) { Icon(Icons.Default.Download, stringResource(Res.string.dlmenu_download)) }` (`androidx.compose.material.icons.filled.Download`, from material-icons-extended), with `val downloads = LocalPlayerUi.current.downloads`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/FeedScreen.kt ui/src/commonMain/kotlin/HistoryPane.kt ui/src/commonMain/kotlin/player/QueuePanel.kt
grep -q 'dlmenu_card_title' ui/src/commonMain/kotlin/FeedScreen.kt
grep -q 'dlmenu_download' ui/src/commonMain/kotlin/HistoryPane.kt
grep -q 'dlmenu_download' ui/src/commonMain/kotlin/player/QueuePanel.kt
```

## Risks
- `QueuePanel` is shown inside the player screen; its new button must not widen rows past the panel on phones; use the same `IconButton` size as the others.
- Do not edit `strings_feed.xml`, `strings_history.xml` or `strings_player.xml` (other siblings own player strings); all new strings live in `strings_download_menu.xml`.
- On Android a manifest-only item still queues; the row then shows "Download unavailable" in the Downloads tab (grill §1).
