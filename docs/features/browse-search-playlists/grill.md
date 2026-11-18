# Grill: browse search and playlists

The user asked for these five items:

1. In Browse, searching makes the filter chips jump to a new line. On desktop the app bar row is left empty and the chips sit below it.
2. The search bar is global. Once the user types, the search icon becomes a chip/tag picker for the extension(s) the search runs on.
3. The source picker allows several sources at once, e.g. YouTube and Twitch.
4. A channel's Playlists tab uses the new playlist look (a mosaic) instead of one thumbnail per card.
5. Inside a playlist, the user can go back and can see which channel it is from. A synced playlist looks clearly different from a local one.

The prototype is on branch `proto/browse-playlists` (worktree `~/Projects/tyba.worktrees/proto-browse-playlists`), which the user tested in the Flatpak. Use it as a reference for look and behaviour only and rewrite properly: string resources in every locale, settings persisted, no `Proto*` globals, no `protoVariant`.

## Decisions

### Search scope (items 1, 2, 3)
- **Where the scope lives.** The scope selector is inside the search field, on both the desktop header field (`DesktopShell.kt` `SearchField`) and the phone/rail field (`BrowseScreen.kt`). One shared scope: an empty set means all.
- **Leading control.** It shows the plain search icon when the scope is all and the field is empty. Otherwise it shows the picked sources' icons as an avatar stack, typing or not, empty field or not. Clicking the leading control (the search icon included) opens the scope panel.
- **Scope panel layout.** "Todas" plus one toggle chip per searchable source. It sits under the field with the same left edge and width, clamped inside the window, with chips in a `FlowRow` that wraps. It has no "Buscar em" label.
- **Opening and closing the panel.**
  - It opens when the user types or clicks the leading control.
  - It closes on Esc, on a click outside, on focus loss, when leaving Browse or the tab changes, and on clear.
  - Esc and outside clicks only close the panel and drop focus. They never clear the text.
- **Clearing.** Only a trailing trash icon (onSurfaceVariant tint, not black) clears the query and the results. The Browse app bar's close action is removed.
- **What a search queries.** It runs only on the scoped sources.
- **Cache.** Results are cached per (query, source) with a 10 min TTL, so a long-open tab does not show stale results.
- **Changing scope with results on screen.** Adding a source fetches only the missing sources. Results, grid scroll and chips stay, and skeletons appear only at the end. Removing a source filters its items out locally, with no refetch and no blank state. Nothing nulls the results on a scope change.
- **Search keys.**
  - Typing `<trigger><key> ` at the start of the query (e.g. `!yt gta`) sets the scope to that one source and strips the key from the text. The leading control then shows that source's icon.
  - The trigger is a persisted setting: `!`, `:` or `%`, default `!`.
  - Each source's key is persisted and editable in Settings > Extensions. The default is the shortest unique lowercase prefix of the display name, at least 2 characters, with built-in defaults youtube=`yt` and twitch=`tw`.
  - While the query starts with the trigger, panel chips read "YouTube · !yt".
- **Results source chip row.** The result source FilterChip row is removed, and the scope is the only filter. This fixes item 1.

### Browse bar: sources and sections (item 3 and the user's follow-ups)
- **Explore follows the scope.** Explore's own source picker (`SourceMenuChip`) is removed.
- **One source in scope.** The bar shows a "source ✕" chip (✕ resets to all) followed by that source's Explore section chips inline.
- **Two or more sources, or all.** One "Seções ▾" chip opens a popup with a header per source (icon and name) and that source's section chips. With 2+ sources and no search, Explore shows the mixed feed restricted to those sources.
- **The bar during a search.** It stays visible while results are shown or loading, in the same place as without a query. It sits in the app bar row on desktop/rail and under the field on phone.
- **Sections while searching.** No section is shown as selected during a search. Picking a section leaves the search (clears query and results), keeps the scope and shows that section's feed. Picking one from the popup sets the scope to that section's source.
- **No lone rows.** On desktop no row sits alone: no empty app bar row and no chip row jumping to a new line.

### Channels in search results
- **Channel strip.** Channel chips leave the chip bar. Above the videos, a full-width "Canais" strip shows up to 20 round avatars with names (matching subscriptions plus result creators, deduplicated) and a "Ver todos · N" button. A divider follows, then the videos.
- **Channels-only view.** "Ver todos" switches the grid to a channels-only grid with larger avatars, a "Canais · N" header and "Voltar aos vídeos". A new search goes back to videos.

### Channel playlists tab (item 4)
- **Card.** Same card as Library's `PlaylistCard`: a `Mosaic` (big tile plus 2 stacked) with a count badge and the title (prototype variant A).
- **Thumbnails.** Add an optional `thumbnails: List<String>` to `PlaylistRef` in extension-api, with a minor API version bump and a doc note. When it is empty, the host lazily fetches the first page of each visible playlist (`library.remotePlaylist`), caches it in memory and shows `ref.thumbnail` until it loads. Updating the extensions in `tyba-extensions` is out of scope; file it as a follow-up issue.

### Playlist origin and synced vs local (item 5)
- **Back.** The existing back stays.
- **Header chips (prototype variant A).** Under the title, an AssistChip shows the channel's avatar and name and opens the channel. A second chip says one of:
  - "Sincronizada · <extension> · há X" (tonal) for a synced playlist;
  - "Remota · <extension>" for an unsaved remote one;
  - "Local" (outlined) for a local one.
  The extension shows its real name and icon.
- **Library grid.** Synced cards get a sync icon plus the extension icon badge on the top-left of the mosaic.
- **Channel data.** `RemotePlaylistRoute` carries `creatorId`, `creatorName` and `creatorAvatar` from `ChannelScreen` (or from `PlaylistRef.creator`). The `Playlist` entity gains `remoteCreatorId`, `remoteCreatorName` and `remoteCreatorAvatar` through a Room migration. They are filled when saving a synced playlist and on sync.
- **Editing synced playlists.** They show no local edit actions (rename, reorder, remove items), because the source owns them. Check the current code: if they are editable today, remove that only for synced ones.

## Assumptions
- All new user-facing strings go into the string resources of every existing locale. Non-English locales may get English text where a translation is unknown.
- `tyba-extensions` changes (filling `thumbnails`) are a follow-up issue, not part of this batch.
