---
id: 001.2
title: Channel Playlists tab with Mosaic cards; PlaylistRef.thumbnails (API 1.15.0) plus lazy first-page fallback; follow-up issue for tyba-extensions
wave: 001
depends_on: []
---

## Goal
Grill item 4 ("Channel playlists tab"). A channel's Playlists tab shows the same card as Library's `PlaylistCard`: a `Mosaic` (big tile plus 2 stacked) with a count badge and the title (prototype variant A), not one thumbnail per card. Thumbnails come from a new optional `PlaylistRef.thumbnails: List<String>` (extension API 1.15.0, additive). When an extension leaves it empty, the host lazily fetches the first page of each visible playlist (`library.remotePlaylist`), caches it in memory and shows `ref.thumbnail` until it loads. File the follow-up issue in tyba-extensions to fill the field.

## Scope
In: `Api.kt` field and version, ADR 0002 note, the core in-memory thumbnail cache, the channel tab card (grid and list layouts), tests, the issue.
Not in: changes to `tyba-extensions` (issue only), `RemotePlaylistRoute` creator fields and anything about playlist origin (002.2 changes the `RemotePlaylistRoute(...)` call in `ChannelScreen.kt` later; leave that call's arguments as they are), Library's own `PlaylistCard` (read only).

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `docs/adr/0002-extension-format.md`
- `core/src/commonMain/kotlin/library/PlaylistThumbnails.kt` (new)
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonTest/kotlin/extension/ChatTest.kt`
- `core/src/commonTest/kotlin/library/PlaylistThumbnailsTest.kt` (new)
- `ui/src/commonMain/kotlin/ChannelScreen.kt`

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` ("Channel playlists tab"), `docs/adr/0002-extension-format.md` (the `## API 1.14.0 (additive)` section: style to copy), `extension-api/src/commonMain/kotlin/Api.kt` (`API_VERSION`, `PlaylistRef`), `core/src/commonMain/kotlin/extension/Compat.kt` (`requireLoadable`: refuses a `minApi` newer than `API_VERSION`), `core/src/commonMain/kotlin/library/Channel.kt` (`Library.remotePlaylist`), `core/src/commonMain/kotlin/library/Library.kt` (`branding` lazy cache: the pattern), `core/src/commonTest/kotlin/library/ChannelTest.kt` (how a test extension with `playlist()` is installed), `ui/src/commonMain/kotlin/ChannelScreen.kt` (`PlaylistCell`, the `CreatorTab.PLAYLISTS` branch), `ui/src/commonMain/kotlin/PlaylistsSection.kt` (read only: `PlaylistCard`, `PlaylistArt`, `Mosaic`, `Badge`, `BadgeIcon`, `OnScrim`), `core/.../library/Playlists.kt` (`PREVIEW_COUNT`). Prototype for look only: `git show proto/browse-playlists:ui/src/commonMain/kotlin/ProtoPlaylist.kt` (`protoThumbs`, `ProtoPlaylistCell` variant 0). Explicit API mode in `:core` and `:extension-api`. UI text only from string resources (this plan needs no new string: reuse `channel_playlist_count` and `a11y_sr_playlist_open`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Api.kt`: `API_VERSION = "1.15.0"`; `PlaylistRef` gains, as its last field:
   ```kotlin
   /** Up to the first few item thumbnails, for the playlist's mosaic (API 1.15.0). Empty: the host fetches the first page itself. */
   val thumbnails: List<String> = emptyList(),
   ```
2. `ChatTest.kt`: its `requireLoadable(manifest(minApi = "1.15.0"))` "newer is refused" case now loads; change it to `"1.16.0"`. Grep the core tests for any other `"1.15.0"` used as "too new" and bump those the same way.
3. `docs/adr/0002-extension-format.md`: append after the 1.14.0 section:
   `## API 1.15.0 (additive)` with: `PlaylistRef.thumbnails` (optional, up to the first 3 item thumbnails in playlist order) lets the host draw the playlist mosaic without fetching the playlist; without it the host fetches the first page of each visible playlist once per session. No `minApi` bump: an older host ignores the field. TS line: `// PlaylistRef gains: thumbnails?: string[]`.
4. `PlaylistThumbnails.kt` (new, core):
   ```kotlin
   /** In-memory mosaic thumbnails of remote playlists, by (source, playlist id); lives as long as the Library. */
   public class PlaylistThumbnailCache internal constructor() {
       public fun peek(source: String, playlistId: String): List<String?>?
       // internal put; bounded (keep the newest 500 entries, LinkedHashMap with removeEldestEntry), guarded by a Mutex or synchronized
   }
   /** [ref].thumbnails when it has any; else the cached or freshly fetched first page's first PREVIEW_COUNT thumbnails. A failed fetch caches an empty list (no retry this session) and returns it. */
   public suspend fun Library.playlistThumbnails(source: String, ref: PlaylistRef): List<String?>
   ```
   `Library.kt`: add `public val playlistThumbnails: PlaylistThumbnailCache by lazy { PlaylistThumbnailCache() }` next to `branding` (name the property so it does not clash with the extension function; e.g. `playlistThumbs`).
5. `PlaylistThumbnailsTest.kt` (core): a ref with `thumbnails = ["a","b","c"]` returns them and makes no extension call (no extension installed: it must not throw); a ref without thumbnails uses an installed test extension whose `playlist()` returns 4 items with thumbnails `t1..t4` -> `[t1,t2,t3]`, and `peek` returns the same afterwards; a second call after uninstalling the extension still returns `[t1,t2,t3]` (cached); a failing `playlist()` gives `[]` and does not throw. Also a `PlaylistRef` JSON without `thumbnails` decodes to `emptyList()` and one with `"thumbnails":["x"]` to `["x"]` (`lenientJson`).
6. `ChannelScreen.kt`: replace `PlaylistCell(ref, layout, onClick)` with a `RemotePlaylistCard(library, source, ref, layout, onClick)` (private, same file):
   - thumbnails: `val thumbs by produceState(library.playlistThumbs.peek(source, ref.id) ?: ref.thumbnails.ifEmpty { listOf(ref.thumbnail) }, source, ref.id) { value = library.playlistThumbnails(source, ref).ifEmpty { listOf(ref.thumbnail) } }`. Pass `Mosaic` the list as is when it has `PREVIEW_COUNT` or more, else just its first element (one image fills the art; `Mosaic` already does this for fewer than 3).
   - grid (`!layout.list`): same structure and modifiers as Library's `PlaylistCard` (clip `shapes.largeIncreased`, `contrastOutline`, hover tone, clickable with `onClickLabel = a11y_sr_playlist_open` and `Role.Button`, padding `Spacing.sm`), art = `Box(fillMaxWidth().aspectRatio(16f/9f).clip(shapes.large)) { Mosaic(...); count badge bottom-end }`, then the title (`titleMedium`, 2 lines). The count badge is the Library one: `Badge(Alignment.BottomEnd) { Row { BadgeIcon(PlaylistPlay, null); Text("$count", labelSmall, OnScrim) } }`, only when `ref.itemCount != null` (`BoxScope.Badge` and `BadgeIcon` are internal in `Media.kt`). Do not edit `PlaylistsSection.kt`.
   - list (`layout.list`): a row like Library's `PlaylistRow`: the same art at `Sizes.rowThumbnail` width, then title and `channel_playlist_count` line.
   - semantics: the card merges descendants with contentDescription "<title>, <count line>" like `playlistSemantics`.
   The `RemotePlaylistRoute(...)` built on click stays exactly as today.
7. File the follow-up issue (tyba-extensions has the `issues` setting on). From `/home/fedora/Projects/tyba-extensions` (no file changes there):
   ```sh
   cd /home/fedora/Projects/tyba-extensions && mst issue new "Fill PlaylistRef.thumbnails (host API 1.15.0)" --body "Host API 1.15.0 adds optional PlaylistRef.thumbnails: string[] (up to the first 3 item thumbnails in playlist order), see tyba docs/adr/0002-extension-format.md, API 1.15.0. Without it the host fetches the first page of every visible playlist in a channel's Playlists tab to draw the mosaic. Fill it in playlists() (and resolvePlaylist()) wherever the source's listing already has the item thumbnails, and add thumbnails?: string[] to PlaylistRef in sdk/tyba.d.ts. No minApi bump needed."
   ```
   Put the issue URL or number it prints in the commit message of the ADR step (or the final commit). If `mst issue new` fails (token, network), do not retry more than once: write the exact title and body under a `## Follow-up` heading at the end of this plan's report and continue.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*PlaylistThumbnailsTest*' --tests '*ChatTest*' --tests '*ApiV14Test*' --tests '*ChannelTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:compileAndroidMain :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :harness:test
grep -q 'API_VERSION: String = "1.15.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val thumbnails: List<String> = emptyList()' extension-api/src/commonMain/kotlin/Api.kt
grep -q '## API 1.15.0' docs/adr/0002-extension-format.md
! grep -q 'private fun PlaylistCell' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'Mosaic(' ui/src/commonMain/kotlin/ChannelScreen.kt
```

## Risks
- Each visible playlist without thumbnails costs one extension call; `Pacers` already rate-limit per host. Key `produceState` on (source, id) so scrolling back reuses the cache, and never refetch on recomposition.
- The harness encodes without defaults, so existing recordings stay valid with an empty `thumbnails`; `:harness:test` checks that.
- Do not touch `PlaylistsSection.kt` (002.2 edits it in the next wave); copy small private helpers instead of moving them.
