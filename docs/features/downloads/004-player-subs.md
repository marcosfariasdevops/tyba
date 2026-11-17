---
id: 004.3
title: Download button on the player screen; "Always archive" in the subscription menu
wave: 004
depends_on: [003.1]
---

## Goal
Grill §2: a Download button on the player screen ("Download unavailable" when nothing can be downloaded, grill §1). Grill §5: an "Always archive" flag on a subscription, set from the subscription menu.

## Scope
In: `PlayerScreen.kt` and `strings_player.xml`; `SubscriptionsPane.kt` and `strings_subscriptions.xml`.
Not in: other menus (004.2), the Downloads tab (004.1), settings (004.4). No core changes.

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_player.xml`
- `ui/src/commonMain/kotlin/SubscriptionsPane.kt`
- `ui/src/commonMain/composeResources/values/strings_subscriptions.xml`

## Steps
Context (merged before this wave): `player.downloads` (`PlayerUi.downloads`, a `DownloadManager`: `download(item, audioOnly)`, `downloads()`, `supportsManifests`); `chooseDownload(streams, type, maxHeight, audioOnly, audioLanguage, manifests)` and `DownloadChoice.Unavailable` in `core/src/commonMain/kotlin/download/Choice.kt`; `NowPlaying.offline`, `.streams`, `.live`, `.audioOnly` in `core/src/commonMain/kotlin/player/Controller.kt`; `Library.setAlwaysArchive(key, on)` in `download/DownloadSettings.kt`; `Subscription.alwaysArchiveSinceMillis`; `downloadKey()` in `download/Metadata.kt`. Read `PlayerScreen.kt` (`Controls`, the bottom-right `Row` of icon buttons) and `SubscriptionsPane.kt` first. All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_player.xml`: add `player_download` = `Download`, `player_downloading` = `Downloading`, `player_downloaded` = `Downloaded`, `player_download_unavailable` = `Download unavailable`, `player_download_added` = `Added to downloads`.
2. `PlayerScreen.kt` `Controls`: in the bottom-right row, before the screenshot button, when `!n.live`:
   - `val entry` = the row of `player.downloads.downloads()` (collected once in `PlayerScreen` with `collectAsState(emptyList())` and passed down, or collected in `Controls` with `remember`) whose `source`/`itemId` match `n.item`.
   - `val unavailable = n.streams?.let { chooseDownload(it, n.item.type, null, n.audioOnly, null, player.downloads.supportsManifests) } is DownloadChoice.Unavailable`.
   - DONE or `n.offline` → disabled `IconButton` with `Icons.Default.DownloadDone`, content description `player_downloaded`; QUEUED/RUNNING → disabled `Icons.Default.Downloading`, `player_downloading`; `unavailable` → disabled `Icons.Default.Download`, `player_download_unavailable`; else enabled `Icons.Default.Download`, `player_download` → `scope.launch { player.downloads.download(n.item, audioOnly = n.audioOnly); snackbar.showSnackbar(added) }` (use the screen's existing `SnackbarHostState` and `scope`; pass them into `Controls` like the other callbacks if needed). Icons come from material-icons-extended (`androidx.compose.material.icons.filled.Download`, `DownloadDone`, `Downloading`).
3. `strings_subscriptions.xml`: add `subs_always_archive` = `Always archive`, `subs_always_archive_on` = `Always archived`.
4. `SubscriptionsPane.kt`: in each row's `DropdownMenu`, after "Groups", a `DropdownMenuItem` with text `subs_always_archive` and a trailing `Checkbox(checked = sub.alwaysArchiveSinceMillis != null, onCheckedChange = null)`; click → `menu = false; scope.launch { library.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) }`. In the supporting `Column`, add `Text(stringResource(Res.string.subs_always_archive_on))` when the flag is set. Only items published after the flag was set are archived (the manager's rule), so nothing else is needed here.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PlayerScreen.kt ui/src/commonMain/kotlin/SubscriptionsPane.kt
grep -q 'player_download' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'setAlwaysArchive' ui/src/commonMain/kotlin/SubscriptionsPane.kt
```

## Risks
- The player's controls row is already full on phones; the new icon is hidden for live items and must not push the fullscreen button off screen. If it does, put it in the Details column below the title instead of the controls.
- `chooseDownload` here passes no height (only "is anything downloadable"); the real choice uses the download-quality setting in the manager.
- Siblings own `QueuePanel.kt` (also under `player/`) and its strings file; do not touch them.
