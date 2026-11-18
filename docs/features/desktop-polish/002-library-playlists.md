---
id: 002.2
title: Library - Playlists section (list, open, play all, remove items, create, rename, delete)
wave: 002
depends_on: [001.3]
---

## Goal
Grill Q3: the Library gets a Playlists section next to Queue, History and Downloads: the built-in Liked and Watch later first, then the user's playlists; open one to see its items, play it, remove items; create, rename and delete user playlists.

## Scope
In: `LibrarySection.PLAYLISTS`, a new `PlaylistsSection.kt`, its strings, the Library line of `navigation.md`.
Not in: the like / watch-later / save-to-playlist controls in item menus and the player (003.1), reordering items.

## Files
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_playlists.xml` (new)
- `docs/features/ui/navigation.md`

## Steps
Context (merged before this wave): `core/.../library/Playlists.kt` (001.3: `BuiltinPlaylist`, `Playlist`, `PlaylistEntry`, `PlaylistSummary`, `playlists()`, `playlistEntries(id)`, `createPlaylist`, `renamePlaylist`, `deletePlaylist`, `removeFromPlaylist`, `PlaylistEntry.toPlayItem()`); `Library.playNext`, `enqueue` (`Queue.kt`). Read `AGENTS.md`, `LibraryScreen.kt` (sections, `SectionTabs`, `QueueSection`), `HistorySection.kt` (a section with its own `AppBar` + `tabs()`), `Components.kt` (`AppBar`, `IconAction`, `EmptyState`, `ConfirmDialog`) and `Media.kt` (`MediaRow`, `MediaGrid`, `GridLayout`, `ItemAction`). Use `androidx.compose.ui.backhandler.BackHandler` (already a dependency, used in `App.kt`). All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_playlists.xml` (keys prefixed `playlists_`): `playlists_title` = `Playlists`, `playlists_liked` = `Liked`, `playlists_watch_later` = `Watch later`, `playlists_new` = `New playlist`, `playlists_name` = `Name`, `playlists_create` = `Create`, `playlists_rename` = `Rename`, `playlists_delete` = `Delete playlist`, `playlists_delete_title` = `Delete %1$s?`, `playlists_delete_body` = `The playlist is removed. Its videos stay where they are.`, `playlists_count` = `%1$d items`, `playlists_empty` = `Nothing here yet`, `playlists_play_all` = `Play all`, `playlists_remove` = `Remove from playlist`, `playlists_save` = `Save`.
2. `PlaylistsSection.kt`:
   - `@Composable internal fun playlistLabel(p: Playlist): String` → `playlists_liked` / `playlists_watch_later` for built-ins, else `p.name` (003.1 reuses it).
   - `@Composable internal fun PlaylistNameDialog(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit)`: `AlertDialog` with a single-line `OutlinedTextField` (`playlists_name`), confirm disabled while blank (003.1 reuses it).
   - `@Composable internal fun PlaylistsSection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, tabs: @Composable () -> Unit)`: `var open by rememberSaveable { mutableStateOf<Long?>(null) }`.
     - List view (`open == null`): `AppBar(nav_library) { IconAction(Icons.Default.Add, playlists_new) }`, `tabs()`, then rows from `playlists()`: a 16:9 `Thumbnail` of the summary's first item (`Sizes.rowThumbnail` wide; icon `Icons.Default.ThumbUp` / `Icons.Default.WatchLater` / `Icons.AutoMirrored.Filled.PlaylistPlay` over it when there is none), label, `playlists_count`; click sets `open`. User playlists get a trailing overflow with Rename (`PlaylistNameDialog`) and Delete (`ConfirmDialog`, destructive). Skeletons while `null`. `ScrollToTopOnReselect(Routes.LIBRARY, gridState)`.
     - Detail view (`open != null`): `BackHandler { open = null }`; `AppBar(label, onBack = { open = null }) { Play all; Rename/Delete for user playlists }`; entries from `playlistEntries(id)` as `MediaRow(item, { onPlay(item) }, actions = listOf(ItemAction(playlists_remove, Icons.Default.Close) { removeFromPlaylist(...) }))`; `EmptyState(Icons.AutoMirrored.Filled.PlaylistPlay, playlists_empty)` when empty. Play all: `entries.drop(1).asReversed().forEach { library.playNext(it.toPlayItem()) }` then `onPlay(first)` (the rest plays next, in order, ahead of the existing queue). If the open playlist disappears (deleted), go back to the list.
3. `LibraryScreen.kt`: `LibrarySection` becomes `QUEUE, HISTORY, PLAYLISTS(Res.string.playlists_title), DOWNLOADS`; route `PLAYLISTS -> PlaylistsSection(library, onPlay, width, tabs)`. The stored section is by name, so existing settings still resolve.
4. `docs/features/ui/navigation.md`, item 3 (Library): Queue, History, Playlists and Downloads; Playlists lists Liked and Watch later first, then the user's.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/PlaylistsSection.kt ui/src/commonMain/kotlin/LibraryScreen.kt
grep -q 'PLAYLISTS' ui/src/commonMain/kotlin/LibraryScreen.kt
grep -q 'fun playlistLabel' ui/src/commonMain/kotlin/PlaylistsSection.kt
grep -q 'fun PlaylistNameDialog' ui/src/commonMain/kotlin/PlaylistsSection.kt
grep -q 'removeFromPlaylist' ui/src/commonMain/kotlin/PlaylistsSection.kt
```

## Risks
- Four segments in `SectionTabs` (capped at `Sizes.textMax`, 420dp) must fit "Downloads" and "Playlists" at 360dp; keep `maxLines = 1` and check the labels do not ellipsize badly.
- Do not edit `Media.kt`, `App.kt` or `Components.kt` (002.1 owns them in this wave).
