---
id: 001.2
title: Remote playlist screen - header with mosaic cover, item count and Play all
wave: 001
depends_on: []
---

## Goal
Grill item 7: the remote playlist screen (a channel's playlist, opened from the channel's Playlists tab) gets a header above its items: a mosaic cover in the style of the Library playlist cards, the title, the item count and a Play all button. Today it is only an app bar and the item grid.

## Scope
In: `RemotePlaylistScreen.kt` (header, Play all); `PlaylistsSection.kt` (make the mosaic reusable, no visual change to Library playlists); `ChannelScreen.kt` (one line: pass the playlist's thumbnail and count into the route).
Not in: the extension API or core, `Media.kt`/`Theme.kt` (001.1 owns them), `UiShots.kt` (the existing `remote-playlist` shot covers this), new strings (reuse the existing ones below).

## Files
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`

## Steps
Context: read `RemotePlaylistScreen.kt` in full, `PlaylistsSection.kt` (`PlaylistsSection` "Play all" logic, `PlaylistCard`, `PlaylistMosaic`, `MosaicTile`), `ChannelScreen.kt` around `PlaylistCell` and its `RemotePlaylistRoute(...)` call (~line 307) and the channel header item (a full-span `item(key = "header", span = { GridItemSpan(maxLineSpan) })` inside `MediaGrid`, the pattern to copy), `Media.kt` (`GridLayout.inset`, `Badge`, `BadgeIcon`), `Theme.kt` (`Sizes`, `Spacing`, `Scrim`, `OnScrim`), `extension-api/src/commonMain/kotlin/Api.kt` (`PlaylistRef`: `thumbnail`, `itemCount: Long?`), `core/.../library/Playlists.kt` (`PREVIEW_COUNT`). Existing strings: `playlists_play_all` ("Play all", strings_playlists.xml), `channel_playlist_count` ("%1$d videos", strings_channel.xml). All UI text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. `PlaylistsSection.kt`: split `PlaylistMosaic` into a reusable
   ```kotlin
   /** One image fills the art; from three on, the first takes two thirds and the next two stack beside it. Empty: [emptyIcon] on a plain surface. */
   @Composable
   internal fun Mosaic(thumbnails: List<String?>, emptyIcon: ImageVector, modifier: Modifier = Modifier)
   ```
   with the same drawing as today (`MosaicTile` takes a `String?` thumbnail instead of a `PlaylistEntry`). `PlaylistMosaic(s)` becomes a call to `Mosaic(s.previews.map { it.thumbnail }, <the builtin icon it picks today>, Modifier.fillMaxSize())`. Library playlist cards must look identical.
2. `RemotePlaylistRoute`: add `val thumbnail: String? = null, val itemCount: Long = -1L` (−1 = unknown; a non-null `Long` avoids nullable-primitive navigation arguments). `ChannelScreen.kt`: the `PlaylistCell` click passes `ref.thumbnail` and `ref.itemCount ?: -1L`. Nothing else in `ChannelScreen.kt` changes.
3. `RemotePlaylistScreen.kt`: first item in the `MediaGrid` (before the error item), a full-span `item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header")`: `PlaylistHeader` (private composable in the same file):
   - `Row(Modifier.padding(horizontal = layout.inset, vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically)`.
   - Cover: `Box(Modifier.width(<cover width>).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))` with `Mosaic(thumbs, Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.fillMaxSize())` where `thumbs` = the first `PREVIEW_COUNT` loaded items' thumbnails, or `listOfNotNull(route.thumbnail)` while nothing is loaded. Cover width: `Sizes.playlistCard` when the screen width ≥ `Sizes.railWindow`, else 40% of the width (phone).
   - Beside it, a `Column(Modifier.weight(1f).padding(start = Spacing.lg))`: the title (`route.title`, `headlineSmall`, max 2 lines, ellipsis); the count line (`bodyMedium`, `onSurfaceVariant`): `channel_playlist_count` with `route.itemCount` when ≥ 0, else with the loaded size when no more pages (`cursor == null` and items loaded), else nothing; then a `Button` with `Icons.Default.PlayArrow` + `playlists_play_all`, `padding(top = Spacing.md)`, enabled when items are loaded and not empty.
   - Play all: same as Library playlists: `scope.launch { all.drop(1).asReversed().forEach { library.playNext(it) }; player.open(all.first()) }` over the loaded items mapped with `toPlayItem(route.source)` (it plays what is loaded; do not page further).
   Keep the `LayoutAction` in the app bar and everything below the header unchanged.
4. Build, then render and look: run the acceptance commands and open `build/shots/desktop/remote-playlist.png`, `build/shots/tablet/remote-playlist.png`, `build/shots/phone/remote-playlist.png` and `build/shots/desktop/library-playlists.png` with the Read tool. Expected: a header with the mosaic (or a single image / icon if the fixture has few thumbnails), the title, "N videos" when known, and Play all, aligned to the grid's gutter; phone fits on one row without clipping; Library playlist cards unchanged. Fix and re-run if not.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
grep -q 'internal fun Mosaic' ui/src/commonMain/kotlin/PlaylistsSection.kt
grep -q 'playlists_play_all' ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
grep -q 'itemCount' ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
sh scripts/shots.sh 'remote-playlist'
sh scripts/shots.sh 'library-playlists'
sh scripts/shots.sh 'browse-back-from-playlist'
```

## Risks
- 001.1 changes `GridLayout`/`MediaGrid` in parallel; only call them, never edit `Media.kt` or `Theme.kt`.
- 002.4 edits `ChannelScreen.kt` in the next wave; change only the `RemotePlaylistRoute(...)` call there.
- The `remote-playlist` shot opens the playlist by clicking the text "Starters"; that is the channel cell, not this screen, so the header's title does not interfere. `browse-back-from-playlist` presses Back twice from this screen: keep the app bar's back button.
