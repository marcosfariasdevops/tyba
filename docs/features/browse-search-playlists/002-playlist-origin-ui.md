---
id: 002.2
title: Playlist origin - channel chip and Synced/Remote/Local chip in the playlist header, synced badge on Library cards, RemotePlaylistRoute creator fields, no local edit actions on synced playlists
wave: 002
depends_on: [001.2, 001.3]
---

## Goal
Grill item 5, UI side ("Playlist origin and synced vs local", prototype variant A). Inside a playlist the user keeps the existing back, and under the title sees an AssistChip with the channel's avatar and name that opens the channel, plus a status chip: "Synced · <extension> · <time ago>" (tonal) for a synced playlist, "Remote · <extension>" for an unsaved remote one, "Local" (outlined) for a local one, the extension with its real name and icon. Library cards of synced playlists get a sync icon plus the extension icon as a badge on the top-left of the mosaic. `RemotePlaylistRoute` carries the channel (`creatorId`, `creatorName`, `creatorAvatar`) from `ChannelScreen`, and saving passes it on so 001.3's columns are filled. Synced playlists show no local edit actions.

## Scope
In: `RemotePlaylistRoute` fields and the call that builds it, the header chips (`PlaylistHeader.kt` slot + a new `PlaylistOrigin.kt`), `RemotePlaylistScreen.kt`, `PlaylistsSection.kt` (header chips, card/row badge, rename hidden for synced), strings in every locale, a UI test.
Not in: the database (001.3), the Mosaic channel card (001.2, already merged: only change the `RemotePlaylistRoute(...)` arguments in `ChannelScreen.kt`), Browse.

## Files
- `ui/src/commonMain/kotlin/PlaylistOrigin.kt` (new)
- `ui/src/commonMain/kotlin/PlaylistHeader.kt`
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_playlist_origin.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_playlist_origin.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_playlist_origin.xml` (new)
- `ui/src/jvmTest/kotlin/PlaylistOriginTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` ("Playlist origin and synced vs local"), `ui/src/commonMain/kotlin/PlaylistHeader.kt`, `RemotePlaylistScreen.kt` (route, `saved`, the save button calling `addSyncedPlaylist`), `PlaylistsSection.kt` (the open-playlist branch with `PlaylistHeader`, header buttons, `PlaylistCard`, `PlaylistRow`, `PlaylistMenu`, `PlaylistArt`, `PlaylistLine`), `ChannelScreen.kt` (where `RemotePlaylistRoute(...)` is built: `route.creatorId`, `info?.name`, `info?.avatar`, `route.name`, `route.avatar`), `Components.kt` (`Avatar`, `Shell.openChannel`, `ChannelRoute`), `ExtensionIcon.kt` (`ExtensionIcon`, `rememberExtensionIcons`), `Media.kt` (`relativeTime`, `BoxScope.Badge`). 001.3 added `Playlist.remoteCreatorId/Name/Avatar` and the rename guard; 001.2 added the channel Mosaic card. Prototype for look only (globals, variants and Portuguese literals must not be copied): `git show proto/browse-playlists:ui/src/commonMain/kotlin/ProtoPlaylist.kt` (`ProtoChannelChip`, `ProtoStatusChip`, `ProtoCardBadge`; variant A = index 0) and `git diff origin/dev...proto/browse-playlists -- ui/src/commonMain/kotlin/PlaylistHeader.kt ui/src/commonMain/kotlin/PlaylistsSection.kt ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`. UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `RemotePlaylistScreen.kt`: `RemotePlaylistRoute` gains `val creatorId: String? = null, val creatorName: String? = null, val creatorAvatar: String? = null` (defaults keep saved back stacks decodable). `ChannelScreen.kt`: build it with `creatorId = route.creatorId, creatorName = info?.name ?: route.name, creatorAvatar = info?.avatar ?: route.avatar` (when a `PlaylistRef.creator` is present, prefer it). The save button passes `PlaylistRef(route.playlistId, route.title, "", creator = route.creatorId?.let { CreatorRef(it, route.creatorName ?: it, route.creatorAvatar) })`.
2. `PlaylistOrigin.kt` (new):
   ```kotlin
   internal enum class OriginKind { LOCAL, SYNCED, REMOTE }
   internal data class PlaylistOrigin(val kind: OriginKind, val extensionId: String?, val syncedAtMillis: Long?, val channel: ChannelRoute?)
   @Composable internal fun OriginChips(origin: PlaylistOrigin)          // FlowRow: channel chip (if any) + status chip
   @Composable internal fun SyncedBadge(extensionId: String?, modifier: Modifier)  // the Library card badge
   ```
   - Channel chip: `AssistChip(onClick = { shell.openChannel(channel) }, label = name (1 line, ellipsis), leadingIcon = Avatar(name, avatar, 20.dp))`, `onClickLabel`/content description `origin_open_channel(name)`.
   - Status chip: not a button (no dead click target): a chip-shaped `Surface` (`AssistChipDefaults.shape`, height 32.dp, horizontal padding 8.dp, `Row` with 18.dp leading icon, `Spacing.sm` gap, `labelLarge` text). SYNCED: `secondaryContainer` fill, leading `Icons.Default.Sync`, then the extension's `ExtensionIcon` (16.dp) and text `origin_synced(extName, relativeTime(syncedAtMillis))` (when `syncedAtMillis` is null use `time_now`). REMOTE: `secondaryContainer` fill, leading `ExtensionIcon`, text `origin_remote(extName)`. LOCAL: transparent with a 1.dp `outline` border, leading `Icons.Default.Edit`, text `origin_local`. `extName` = the installed extension's name through `LocalExtensionTexts.current.of(id, name)` (`library.db.extensions().observeInstalled()`), falling back to the raw id; icon from `rememberExtensionIcons`.
   - `SyncedBadge`: top-left, padding 6.dp, a `tertiary` rounded (`shapes.small`) pill with `Icons.Default.Sync` (14.dp, `onTertiary`) and the extension's `ExtensionIcon` (14.dp); semantics cleared (the card's merged description says "Synced" already through `PlaylistLine`).
3. `PlaylistHeader.kt`: add a parameter `chips: (@Composable () -> Unit)? = null` (before `actions`), rendered under the `lines` (top padding `Spacing.sm`), in both wide and narrow layouts.
4. `RemotePlaylistScreen.kt`: pass `chips = { OriginChips(PlaylistOrigin(if (saved) SYNCED else REMOTE, route.source, syncedAt, route.creatorId?.let { ChannelRoute(route.source, it, route.creatorName, route.creatorAvatar) })) }`, where `syncedAt` is the saved playlist's `syncedAtMillis` (extend the existing `saved` flow to return the matching `Playlist?` instead of a Boolean).
5. `PlaylistsSection.kt`:
   - Open playlist: `chips = { OriginChips(PlaylistOrigin(if (p.synced) SYNCED else LOCAL, p.remoteSource, p.syncedAtMillis, p.remoteCreatorId?.let { ChannelRoute(p.remoteSource!!, it, p.remoteCreatorName, p.remoteCreatorAvatar) })) }`. Drop the synced line from the header `lines` (the chip now says it); keep the count line.
   - No local edit actions on synced playlists: hide the header Rename button when `p.synced` (keep Delete, Sync now, Clone, Play, Shuffle); in `PlaylistCard`/`PlaylistRow` pass a flag so `PlaylistMenu` shows only Delete for synced playlists. Item removal is already hidden for synced (`actions = if (synced) emptyList()`), and `SaveToPlaylistDialog` already lists no synced playlist: confirm, do not change. There is no reorder action today.
   - `PlaylistArt`: when `s.playlist.synced`, draw `SyncedBadge(s.playlist.remoteSource, Modifier.align(Alignment.TopStart))` over the mosaic (cards and rows share `PlaylistArt`).
6. Strings, new `strings_playlist_origin.xml` in `values`, `values-pt`, `values-zh`:
   - `origin_synced`: "Synced · %1$s · %2$s" / "Sincronizada · %1$s · %2$s" / "已同步 · %1$s · %2$s"
   - `origin_remote`: "Remote · %1$s" / "Remota · %1$s" / "远程 · %1$s"
   - `origin_local`: "Local" / "Local" / "本地"
   - `origin_open_channel`: "Open channel %1$s" / "Abrir canal %1$s" / "打开频道 %1$s"
7. `PlaylistOriginTest.kt` (ui, `runComposeUiTest`, `TestHost(testLibrary())`): insert a synced playlist (`Playlist(name = "S", remoteSource = "yt", remoteId = "PL1", syncedAtMillis = now, remoteCreatorId = "UC1", remoteCreatorName = "Chan")`) and a local one through `library.db.playlists().insert`; render `PlaylistsSection(lib, {}, 800.dp, {})` (as `LayoutSectionsTest` does); open "S": the "Chan" chip and a node whose text starts with the `origin_synced` prefix exist, no node with the `playlists_rename` text exists; back, open the local one: `origin_local` text and the Rename button exist. A `RemotePlaylistRoute` without the new fields decodes from `{"source":"a","playlistId":"b","title":"c"}` with kotlinx JSON.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*PlaylistOriginTest*' --tests '*LayoutSectionsTest*' --tests '*StringResourcesTest*' --tests '*MediaSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'val creatorAvatar: String? = null' ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
grep -q 'creatorId = ' ui/src/commonMain/kotlin/ChannelScreen.kt
! grep -rqn 'Proto\|protoVariant' ui/src/commonMain/kotlin
for l in values values-pt values-zh; do grep -q 'name="origin_synced"' ui/src/commonMain/composeResources/$l/strings_playlist_origin.xml || exit 1; done
```

## Risks
- `PlaylistHeader` is used by both screens; the new parameter must default to null so other callers compile unchanged.
- Older synced playlists have no creator until their next sync (001.3 fills it from the items' creators); the header then shows only the status chip.
- `ChannelScreen.kt` was rewritten around the playlist cell in 001.2: change only the `RemotePlaylistRoute(...)` arguments.
