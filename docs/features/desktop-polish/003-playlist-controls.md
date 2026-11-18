---
id: 003.1
title: Like, Watch later and "Save to playlist..." in item menus and the player
wave: 003
depends_on: [001.2, 001.3, 002.1, 002.2]
---

## Goal
Grill Q3: the shared item menu and the player's overflow menu get a like toggle, a watch-later toggle and "Save to playlist..." (a dialog with a checkbox per playlist and "New playlist").

## Scope
In: `ItemMenu` in `Media.kt`, the player's More menu (`Menu.More`, created by 001.2) in `PlayerScreen.kt`, a new save dialog, new strings.
Not in: the Library Playlists section (002.2, merged), Browse (003.2).

## Files
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/SaveToPlaylistDialog.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_playlists.xml`

## Steps
Context (merged before this wave): `core/.../library/Playlists.kt` (`playlists()`, `playlistsContaining(item)`, `builtinsContaining(item)`, `toggleBuiltin(b, item)`, `setInPlaylist(id, item, on)`, `createPlaylist`, `addToPlaylist`); `PlaylistsSection.kt` (`playlistLabel(p)`, `PlaylistNameDialog`); `Media.kt` `ItemMenu` (now with a `channel_open` entry from 002.1); `PlayerScreen.kt` `Controls` with the top-row More menu (`Menu.More`) from 001.2. Read `AGENTS.md` and those files first. `LocalPlayerUi.current.library` is the `Library`; `LocalNotices.current.show(...)` shows the app snackbar. All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_playlists.xml`, add: `playlists_like` = `Like`, `playlists_unlike` = `Remove from Liked`, `playlists_watch_later_add` = `Save to Watch later`, `playlists_watch_later_remove` = `Remove from Watch later`, `playlists_save_to` = `Save to playlist…`, `playlists_saved` = `Saved to %1$s`, `playlists_done` = `Done`.
2. `SaveToPlaylistDialog.kt`: `@Composable internal fun SaveToPlaylistDialog(item: PlayItem, onDismiss: () -> Unit)`: `AlertDialog` titled `playlists_save_to`; body a scrollable column (max 360dp high) of rows from `library.playlists()`, each `Checkbox(id in containing)` + `playlistLabel(p)`, the whole row toggling (`setInPlaylist(id, item, !on)`, applied at once); then a `TextButton` `playlists_new` (`Icons.Default.Add`) opening `PlaylistNameDialog(playlists_new, "", playlists_create)`, whose confirm runs `val id = createPlaylist(name); addToPlaylist(id, item)`. Confirm button `playlists_done` dismisses.
3. `Media.kt` `ItemMenu`: keep `var saving by remember { mutableStateOf(false) }` outside the `DropdownMenu`, and `if (saving) SaveToPlaylistDialog(item) { saving = false }` after it (the menu closes, the dialog stays). Inside the `DropdownMenu` content (composed only while open, so closed cards start no flows) collect `library.builtinsContaining(item)` and add, after `extra` and the channel entry and before Play next: like (`Icons.Default.ThumbUp` when liked, `Icons.Outlined.ThumbUp` when not; `playlists_unlike` / `playlists_like`), watch later (`Icons.Default.WatchLater` / `Icons.Outlined.WatchLater`; `playlists_watch_later_remove` / `playlists_watch_later_add`), and `playlists_save_to` (`Icons.AutoMirrored.Filled.PlaylistAdd` is taken by "Add to queue": use `Icons.Default.BookmarkAdd`). The toggles call `toggleBuiltin(...)` in `scope.launch`. Entries for live items too (they can be saved).
4. `PlayerScreen.kt` More menu (`Menu.More`): the same three entries at its top for `n.item` (collect `builtinsContaining(n.item)` inside the menu content), separated from the existing entries by a `HorizontalDivider`; "Save to playlist…" opens `SaveToPlaylistDialog(n.item)` from state held in `Controls` (outside the menu). Show a snackbar on the player's own `snackbar` (`playlists_saved` with the label) when liking or adding to Watch later.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/Media.kt ui/src/commonMain/kotlin/SaveToPlaylistDialog.kt ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'toggleBuiltin' ui/src/commonMain/kotlin/Media.kt
grep -q 'SaveToPlaylistDialog' ui/src/commonMain/kotlin/Media.kt
grep -q 'toggleBuiltin' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'SaveToPlaylistDialog' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'createPlaylist' ui/src/commonMain/kotlin/SaveToPlaylistDialog.kt
```

## Risks
- `ItemMenu` is composed twice per card (overflow button and pointer menu); each instance has its own `saving` state, which is fine, but collect flows only inside the open menu, or every card on screen subscribes.
- The player's video is a heavyweight canvas on desktop; a dialog opened over the expanded player is a separate window/popup and draws above it, but check that the `AlertDialog` is not hidden behind the video on desktop. If it is, close the player's overlay menu first and keep the dialog (Compose desktop dialogs are their own windows by default).
- Do not edit `BrowseScreen.kt` or `DesktopShell.kt` (003.2).
