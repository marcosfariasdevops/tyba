---
id: 004.4
title: Settings › Downloads (archive toggle, cap, Wi-Fi only, download quality, location with move)
wave: 004
depends_on: [003.1]
---

## Goal
One Downloads section in Settings: the "Archive as you go" toggle (grill §4, §11), the archive cap (grill §6, default 10 GB), "Archive on Wi-Fi only" (grill §8), the download quality (grill §2: default the same as playback), and the storage location with a move that copies the existing files (grill §7: desktop app storage or `~/Videos/tyba`, Android the app's volumes, SD card included).

## Scope
In: `DownloadSettings.kt` (UI), its strings, one line in `SettingsScreen.kt`.
Not in: the feed card (004.2), the Downloads tab (004.1). No core changes.

## Files
- `ui/src/commonMain/kotlin/DownloadSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_download_settings.xml`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`

## Steps
Context (merged before this wave): core accessors in `core/src/commonMain/kotlin/download/DownloadSettings.kt` (`archiveEnabled/setArchiveEnabled`, `archiveCapBytes/setArchiveCapBytes`, `DEFAULT_ARCHIVE_CAP_BYTES`, `archiveWifiOnly/setArchiveWifiOnly`, `downloadQuality`, `downloadQualityFollowsPlayback`, `setDownloadQuality(q: Quality?)` where null follows playback, `DOWNLOAD_LOCATION_SETTING`); `LocalPlayerUi.current.downloads` (`locations()`, `currentLocation()`, `moveTo(location)`). Read `PlaybackSettings.kt` first and copy its layout (title, `ListItem`s, `TextButton` + `DropdownMenu`, `Switch`). Note the core file has the same name in another package (`io.gitlab.marcosfariasdev.tyba.core.download`); this one is `io.gitlab.marcosfariasdev.tyba.ui`. All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_download_settings.xml` (keys prefixed `dlset_`): `dlset_title` = `Downloads`, `dlset_archive` = `Archive as you go`, `dlset_archive_hint` = `Keep a copy of anything you watch for 30 seconds, at the quality you watched.`, `dlset_cap` = `Archive space`, `dlset_cap_hint` = `The oldest-watched archived items are removed first. Pinned items and manual downloads are never removed.`, `dlset_wifi` = `Archive on Wi-Fi only`, `dlset_quality` = `Download quality`, `dlset_quality_hint` = `For downloads you start yourself.`, `dlset_quality_follow` = `Same as playback`, `dlset_location` = `Location`, `dlset_location_default` = `App storage`, `dlset_move_title` = `Move downloads?`, `dlset_move_body` = `Existing files are copied to %1$s.`, `dlset_move_confirm` = `Move`, `dlset_cancel` = `Cancel`, `dlset_moving` = `Moving…`, `dlset_move_failed` = `Move failed: %1$s`, `dlset_auto` = `Auto`.
2. `DownloadSettings.kt`: `@Composable fun DownloadSettings(library: Library)`; `val downloads = LocalPlayerUi.current.downloads`.
   - Archive toggle: `ListItem` + `Switch` bound to `archiveEnabled()`.
   - Cap: `TextButton` showing the current cap in GB (`"${bytes / 1_000_000_000} GB"`), `DropdownMenu` with 1, 2, 5, 10, 20, 50, 100 GB → `setArchiveCapBytes(n * 1_000_000_000L)`.
   - Wi-Fi only: `ListItem` + `Switch` bound to `archiveWifiOnly()`.
   - Quality: `TextButton` label = `dlset_quality_follow` when `downloadQualityFollowsPlayback()` is true, else `Auto`/`"${h}p"`; menu: Same as playback (`setDownloadQuality(null)`), Auto, then 2160, 1440, 1080, 720, 480, 360, 240, 144.
   - Location: `ListItem` per `downloads.locations()` with a `RadioButton` selected when its path equals the current one (re-read `downloads.currentLocation()` in a `LaunchedEffect` keyed on `library.db.settings().observe(DOWNLOAD_LOCATION_SETTING)`); headline = `dlset_location_default` for the first entry, else `label ?: path`; supporting = the path. Selecting another → confirm `AlertDialog` (`dlset_move_body` with its path) → `moving = true; library.scope.launch { error = runCatching { downloads.moveTo(loc) }.exceptionOrNull()?.message; moving = false }` (the library scope, so the move survives leaving Settings; `moving`/`error` are `mutableStateOf` in the composable); show a `CircularProgressIndicator` + `dlset_moving` while moving and `dlset_move_failed` on error. Disable the radios while moving.
3. `SettingsScreen.kt`: call `DownloadSettings(library)` right after `PlaybackSettings(library)`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/DownloadSettings.kt
grep -q 'DownloadSettings(library)' ui/src/commonMain/kotlin/SettingsScreen.kt
```

## Risks
- `moveTo` copies every file; on a large archive it takes minutes. It runs on `library.scope`; if the user leaves Settings the indicator is gone but the move finishes.
- `strings_playback_settings.xml` and `PlaybackSettings.kt` stay untouched.
