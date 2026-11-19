---
id: 001.3
title: Item actions read model shared by the item menu and the player action row
wave: 001
depends_on: []
---

## Goal
One core read model says what can be done to an item: liked, disliked and watch-later state, and the download offer (available, retry, queued, done, unavailable through `chooseDownload`, none for live). It sits beside the `ItemStatus` lookup from deepening-2. `ItemMenu` (`ui/.../Media.kt:270-329`) and the player action row (`ui/.../player/PlayerActions.kt:83-167`) both render it and act through the same entry points (`Library.toggleBuiltin`, `DownloadManager.download`). The menu then follows the player's download rules (grill answer 4): it offers Download only when the item can be downloaded and is not already queued or done. The `downloadActions` parameter, now threaded through `MediaEntry` (`Media.kt:563-597`), `MediaRow`, `MediaCard` and `ItemMenu`, becomes redundant and goes.

## Scope
In scope:
- New `core/src/commonMain/kotlin/library/ItemActions.kt`: the pure rule plus a `Library` flow.
- `Media.kt`: `ItemMenu` renders the model; `downloadActions` is removed from `ItemMenu`, `MediaRow` (`:433-434`), `MediaCard` (`:480-481`) and `MediaEntry` (`:577-578`) and from every internal call (`:455`, `:462`, `:514`, `:517`, `:589`, `:595`).
- `player/PlayerActions.kt`: the row renders the model; labels stay the player's ("Liked", "Downloading", "Downloaded", "Download unavailable").
- `DownloadsSection.kt:132`: drop `downloadActions = false` (every row there has a download, so the model never offers Download).
- `PlaylistsSection.kt:237`: on a built-in playlist (Liked, Disliked, Watch later) the extra "Remove" action duplicates the menu's own toggle (both end in the same `playlist` row delete); show it only for user playlists (`playlist.builtin == null && !synced`).

Labels stay per surface: the menu keeps "Like / Unlike", "Save to Watch later / Remove from Watch later"; the player keeps "Liked", "Disliked". No new strings.

Not in scope:
- `queueActions` stays a `MediaEntry` / `MediaRow` / `MediaCard` / `ItemMenu` parameter: whether Play next / Add to queue apply depends on the surface (queue rows, now playing, unfinished downloads), not on the item.
- The other one-off `ItemAction` builders show surface actions the model does not cover, so they stay: History "Remove" (`HistorySection.kt:107`), queue "Remove" (`LibraryScreen.kt:181`, `player/QueuePanel.kt:58`), Browse "Subscribe" (`BrowseScreen.kt:260`), the Downloads row actions (`DownloadsSection.kt:105-118`, already driven by core `rowActions`). Do not edit those files.
- `ItemStatus` (`library/ItemStatus.kt`) and `Library.kt` are not changed.
- `ui/.../player/PlayerScreen.kt`, `MusicPlayer.kt` (sibling 001.2): `PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier)` keeps that exact signature, because `PlayerScreen.kt` calls it twice.

## Files
- `core/src/commonMain/kotlin/library/ItemActions.kt` (new)
- `core/src/commonTest/kotlin/library/ItemActionsTest.kt` (new)
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/player/PlayerActions.kt`
- `ui/src/commonMain/kotlin/DownloadsSection.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `ItemActions.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   /** What a Download action may do for an item. */
   public enum class DownloadOffer {
       /** No download row: Download starts one. */
       AVAILABLE,
       /** Failed or its file is missing: Download retries it ([DownloadManager.download] resumes). */
       RETRY,
       /** Queued, running or paused. */
       QUEUED,
       /** Downloaded, or playing from a local file. */
       DONE,
       /** The source gives nothing downloadable (`chooseDownload` says Unavailable, or the manager marked it so). */
       UNAVAILABLE,
   }

   /** What can be done to an item. [download] is null for live items: there is nothing to download. */
   public data class ItemActions(
       val liked: Boolean = false,
       val disliked: Boolean = false,
       val watchLater: Boolean = false,
       val download: DownloadOffer? = DownloadOffer.AVAILABLE,
   )

   /**
    * The rule, pure. [download] is the item's download row, if any; [live], [offline] and [choice] are known only in the player
    * (the playing item is live, plays from a local file, or its streams were resolved).
    */
   public fun itemActions(
       item: PlayItem,
       builtins: Set<BuiltinPlaylist>,
       download: DownloadEntry?,
       live: Boolean = item.type == ContentType.LIVE,
       offline: Boolean = false,
       choice: DownloadChoice? = null,
   ): ItemActions

   /** [itemActions] kept current from the Library (built-in playlists and the item's download row). */
   public fun Library.itemActions(item: PlayItem, live: Boolean = item.type == ContentType.LIVE, offline: Boolean = false, choice: DownloadChoice? = null): Flow<ItemActions>
   ```
   Download rule, first match wins: `live` -> null; `offline` or status `DONE` -> DONE; status `QUEUED`, `RUNNING` or `PAUSED` -> QUEUED; status `FAILED` with `error == UNAVAILABLE_ERROR` (`download/Rules.kt:11`) -> UNAVAILABLE; `choice is DownloadChoice.Unavailable` -> UNAVAILABLE; status `FAILED` or `MISSING` -> RETRY; else AVAILABLE. (Today's player row, `PlayerActions.kt:125-143`, treats PAUSED as downloadable although `DownloadManager.download` ignores a paused row; QUEUED is the honest state.)
   The flow: `combine(builtinsContaining(item), db.downloads().observe().map { rows -> rows.firstOrNull { it.source == item.source && it.itemId == item.itemId } }.distinctUntilChanged()) { b, d -> itemActions(item, b, d, live, offline, choice) }.distinctUntilChanged()`.
3. `Media.kt`, `ItemMenu`:
   - Remove the `downloadActions` parameter. Inside the `DropdownMenu` block (so it is collected only while open, as `builtins` is today at `:293`), collect `remember(player.library, item) { player.library.itemActions(item) }.collectAsState(ItemActions(download = null))` and use `a.liked`, `a.disliked`, `a.watchLater` for the three toggles (labels and icons unchanged, actions unchanged: `toggleBuiltin`).
   - Show the two download entries (`:318-325`) only when `a.download == DownloadOffer.AVAILABLE`. RETRY is left to the Downloads page's Retry; QUEUED, DONE and UNAVAILABLE hide them (answer 4).
   - Update the KDoc at `:269` ("download, download audio" when the item can be downloaded).
   - Remove `downloadActions` from `MediaRow`, `MediaCard`, `MediaEntry` and their calls listed in Scope.
4. `player/PlayerActions.kt`:
   - Replace the `builtins` collection (`:88`) and the download row lookup (`:86`, `:126-129`) with
     `val a by remember(library, n.item, n.live, n.offline, n.streams, n.audioOnly) { library.itemActions(n.item, n.live, n.offline, n.streams?.let { chooseDownload(it, n.item.type, null, n.audioOnly, null, host.player.downloads.supportsManifests) }) }.collectAsState(ItemActions(download = null))`.
   - Like, dislike, watch later read `a.liked`, `a.disliked`, `a.watchLater`; the toggle helper (`:90-94`) is unchanged.
   - The download button from `a.download`: null -> no button; DONE -> `player_downloaded`, disabled; QUEUED -> `player_downloading`, disabled; UNAVAILABLE -> `player_download_unavailable`, disabled; AVAILABLE or RETRY -> `player_download`, enabled, same click as today (`:136-141`).
   - Keep the signature `PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier)`. Drop imports that become unused (`DownloadStatus`, `builtinsContaining`, ...).
5. `DownloadsSection.kt`: remove `downloadActions = false,` (`:132`) and the half of the `// why:` comment at `:130` that explains it (keep the queue half).
   `PlaylistsSection.kt:237`: `actions = if (synced || playlist?.builtin != null) emptyList() else listOf(...)`; read how `playlist` is named in that scope (`:187` uses `playlist?.synced`) and add a `// why: a built-in playlist's own toggle in the item menu removes the item` comment.
6. Tests, new `ItemActionsTest.kt` (`testLibrary()`, `runTest`):
   - `table`: one table of rows `(item type, builtins, download row status/error, live, offline, choice) -> ItemActions`, covering: no row -> AVAILABLE; LIVE type -> download null; `live = true` on a VIDEO -> null; DONE -> DONE; `offline` with no row -> DONE; QUEUED, RUNNING, PAUSED -> QUEUED; FAILED -> RETRY; MISSING -> RETRY; FAILED with `UNAVAILABLE_ERROR` -> UNAVAILABLE; no row with `DownloadChoice.Unavailable` -> UNAVAILABLE; no row with a `DownloadChoice.Single` -> AVAILABLE; builtins {LIKED, WATCH_LATER} -> liked and watchLater true, disliked false.
   - `flowFollowsLibrary`: collect `lib.itemActions(item)`; `toggleBuiltin(LIKED, item)` -> liked; upsert a QUEUED download row -> QUEUED; set it DONE -> DONE; no consecutive duplicates.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ItemActionsTest*' --tests '*ItemStatusTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/library/ItemActions.kt
! grep -rn 'downloadActions' ui/src
! grep -n 'builtinsContaining\|DownloadStatus\.' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'itemActions(' ui/src/commonMain/kotlin/Media.kt
grep -q 'itemActions(' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'fun PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier)' ui/src/commonMain/kotlin/player/PlayerActions.kt
```

## Risks
- Behaviour changes by design: the menu hides Download for queued, paused, done, failed-unavailable items and for failed or missing ones (the Downloads page has Retry); before, it always showed it except on the Downloads page. The player shows "Downloading" (disabled) for a paused download instead of an enabled Download that did nothing.
- The menu's flow observes the whole downloads table; it is collected only while a menu is open (and once in the player), so cost stays as today's `builtinsContaining`.
- `UiShots` (desktop) and ui tests that open an item menu and look for "Download" on an item seeded as downloaded or queued now miss it; update such an assertion only when it relied on the old rule.
- Sibling 001.1 owns `extension/*`, `library/Backup.kt`, `DataSettings.kt`, `ExtensionSettings.kt`, `ManualInstall.kt`, `RemotePlaylistScreen.kt`; sibling 001.2 owns `core/.../player/*`, `testing/.../FakeEngine.kt`, `player/PlayerScreen.kt`, `player/MusicPlayer.kt`. Do not edit them.
