---
id: 003.1
title: Channel page tabs (Videos, Shorts, Live, Playlists, Community), cached first paint, sized skeletons, remote playlist page
wave: 003
depends_on: [002.1, 002.2, 002.3]
---

## Goal
Grill Q2, Q3, Q6 on the channel page. Under the header, a tab row shows only the tabs the source reports (`ChannelInfo.tabs`), Videos selected by default. Videos, Shorts and Live are media grids; Playlists is a grid of playlist cards that open a remote playlist page; Community is a column of read-only post cards (text, images, like/comment counts, an embedded video that plays, polls with static results). On open, the cached header and the selected tab's cached first page are drawn on the first frame and then replaced in place by fresh data; with no cache, skeletons sized like the real header, tab row and cards hold the space.

## Scope
In: `ChannelScreen.kt`, a new post card, a new remote playlist screen and its route, channel strings.
Not in: members-only marks (003.2 adds them in `Media.kt`; cards here get them for free through `PlayItem.membersOnly`), `Components.kt` and the shared skeletons (003.3), feed and search, `UiShots.kt` (004.1). Members-only styling of post cards is 004.1. Shorts use the normal 16:9 media cards (`// shortcut:` comment: no portrait shelf yet).

## Files
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/PostCard.kt` (new)
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt` (new)
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/composeResources/values/strings_channel.xml`

## Steps
Context (merged before this wave): `Channel.kt` (002.1: `ChannelInfo.tabs`, `TabPage`, `cachedChannelInfo`, `cachedTab`, `channelTab`, `remotePlaylist`); `SubscribeDialog` wired into `ChannelScreen.kt` (002.2: keep it the only subscribe path); `CreatorTab`, `PlaylistRef`, `Post`, `Poll`, `PollChoice` in `Api.kt` (001.1); the shots seed with the fake extension (002.3). Read `AGENTS.md`, `docs/features/ui/navigation.md` (Channel page), `ChannelScreen.kt`, `App.kt` (`NavHost`, `composable<ChannelRoute>`, `select(d)` popping channel entries, `Shell(..., openChannel = ...)`), `Media.kt` (`MediaGrid`, `GridLayout`, `MediaEntry`, `MediaRow`, `Thumbnail`, `sectionHeader`, `loadingSkeletons`, `relativeTime`), `Components.kt` (`AppBar`, `Avatar`, `EmptyState`, `ChipRow`), `BrowseScreen.kt` (paging with Load more), `Theme.kt` (`Spacing`, `Sizes`). All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

To see it: `sh scripts/shots.sh 'subscriptions'` renders with the seeded "Fake Channel" (`fake-channel`/`fc-full`, all five tabs). For an ad-hoc look at the channel, temporarily add a shot in `UiShots.kt` (`click("Subscriptions"); click("Fake Channel")`), but do not commit `UiShots.kt` (004.1 owns it).

1. `strings_channel.xml`: add `channel_tab_videos` = `Videos`, `channel_tab_shorts` = `Shorts`, `channel_tab_live` = `Live`, `channel_tab_playlists` = `Playlists`, `channel_tab_community` = `Community`, `channel_tab_empty` = `Nothing here yet`, `channel_playlist_count` = `%1$d videos`, `channel_post_likes` = `%1$s likes`, `channel_post_comments` = `%1$s comments`, `channel_poll_votes` = `%1$s votes`, `channel_post_show_more` = `Read more`, `channel_post_image` = `Post image`, `playlist_remote_empty` = `This playlist is empty`.
2. `ChannelScreen.kt` state:
   - `info`: `produceState<ChannelInfo?>(null, route) { value = library.cachedChannelInfo(route.source, route.creatorId); value = library.channelInfo(route.source, route.creatorId, route.name) }` (the fresh value replaces the cached one in place; a failed refresh returns the cached header with `error`, see 002.1).
   - `selected` tab: `rememberSaveable(route)` holding the serial name; default `VIDEOS` if in `info.tabs`, else the first tab. If `info.tabs` changes and no longer contains it, fall back the same way.
   - Per tab (a `remember(route)` map keyed by `CreatorTab`): `TabState(page: TabPage?, cursor: String?, loading: Boolean, error: String?)`. On first selection of a tab: set `page` from `cachedTab(...)` (instantly), then `channelTab(source, creatorId, tab)` and replace `page` + `cursor`. Load more: `channelTab(..., cursor)` appended (dedupe items by id, playlists by id, posts by id). Errors keep the shown page and set `error` (shown under the tab row as now). Rethrow `CancellationException`.
   - Local-only channels (`!info.hasUploads`, empty `tabs`): keep the current `localChannelItems` behaviour and no tab row.
3. `ChannelScreen.kt` layout, one `MediaGrid` as today:
   - `header` item: unchanged content (banner, avatar, name, subscribers, source, Subscribe via `SubscribeDialog`/Unsubscribe, description, notes). While `info == null`, a `ChannelHeaderSkeleton` (private, in this file, using a private `Box` with `surfaceContainerHigh` like `Components.kt`'s skeleton block) with the same outer padding, an `Sizes.avatarLarge` circle, a name bar of `headlineSmall` line height, a subscriber bar of `bodyMedium` line height, a source bar of `bodySmall` line height, and a button-sized pill (40.dp tall, 112.dp wide). The banner is drawn in a `Box(Modifier.fillMaxWidth().aspectRatio(6f).heightIn(max = 180.dp))` so its space is reserved as soon as the URL is known (cached or fresh), not when the image arrives.
   - `tabs` item (full span) when `info.tabs.size > 1` (a single tab gets a `sectionHeader` with that tab's label instead, e.g. a Shorts-only channel): `PrimaryScrollableTabRow` with one `Tab` per `info.tabs` entry (labels from step 1), `edgePadding = layout.inset`. While `info == null`, a placeholder row of the same height (48.dp) with 3 pill skeletons. Remove the old `sectionHeader("uploads")` when tabs are shown; keep it for local-only channels.
   - VIDEOS/SHORTS/LIVE: `page == null` -> `loadingSkeletons(layout)`; empty -> `EmptyState(channel_tab_empty)` (or the existing `channel_empty` for VIDEOS); else `MediaEntry(it.toPlayItem(route.source), { player.open(play) }, layout, meta = relative time, creatorLink = false)`, key `"${tab}/${id}"`.
   - PLAYLISTS: one cell per `PlaylistRef`: a `Thumbnail(ref.thumbnail, ContentType.VIDEO, badge = itemCount?.let { channel_playlist_count })` with the title under it (`titleSmall`, 2 lines), padding like `MediaCard`; in list layout a row like `MediaRow` (thumbnail `Sizes.rowThumbnail` wide). Click -> `onOpenPlaylist(RemotePlaylistRoute(route.source, ref.id, ref.title))`.
   - COMMUNITY: posts as full-span items, each `PostCard(post, route.source, Modifier.widthIn(max = Sizes.listMax))` centred; skeletons while `page == null` are 3 full-span boxes of 160.dp height.
   - Load more button per tab when its `cursor != null && !loading` (as today).
   - `ChannelScreen` gets a parameter `onOpenPlaylist: (RemotePlaylistRoute) -> Unit`.
4. `PostCard.kt`: `@Composable internal fun PostCard(post: Post, source: String, modifier: Modifier = Modifier)`: an `OutlinedCard`; top row `Avatar(creator name, creator avatar, Sizes.avatar)` + name (`titleSmall`) + `relativeTime(publishedAtMillis)` (`bodySmall`); `post.text` (`bodyMedium`, 6 lines, `channel_post_show_more` toggle when it overflows, detected with `onTextLayout { hasVisualOverflow }`); images: one image -> 16:9 `AsyncImage` cropped, rounded `MaterialTheme.shapes.medium`; more -> a horizontally scrolling `Row` of 200.dp-tall images (content description `channel_post_image`); `post.video` -> `MediaRow(video.toPlayItem(source), { player.open(play) })` inside the card; `post.poll` -> one row per choice: text, and when `votePercent != null` a `LinearProgressIndicator(progress = { pct / 100f })` with `"%.0f%%"` at the end; `totalVotes` -> `channel_poll_votes` with `compactCount`; no voting controls; footer row: `Icons.Outlined.ThumbUp` + `compactCount(likes)` and `Icons.AutoMirrored.Outlined.Comment` (or `ChatBubbleOutline`) + `compactCount(comments)` when known (content descriptions `channel_post_likes`/`channel_post_comments`); the card's click opens `post.url` with `LocalUriHandler` (read-only; no comment threads in-app).
5. `RemotePlaylistScreen.kt`: `@Serializable internal data class RemotePlaylistRoute(val source: String, val playlistId: String, val title: String)`; `@Composable internal fun RemotePlaylistScreen(library: Library, route: RemotePlaylistRoute, onBack: () -> Unit)`: `AppBar(route.title, onBack = onBack) { LayoutAction(library, LayoutScreen.BROWSE, density, width) }`, a `MediaGrid` paging `library.remotePlaylist(route.source, route.playlistId, cursor)` with `loadingSkeletons` on first load, `EmptyState(playlist_remote_empty)`, items as `MediaEntry` (creator links on), Load more; same state pattern as the channel's tabs.
6. `App.kt`: `composable<RemotePlaylistRoute> { entry -> RemotePlaylistScreen(library, entry.toRoute(), onBack = back) }`; the channel destination passes `onOpenPlaylist = { nav.navigate(it) }`; `select(d)` also pops `RemotePlaylistRoute` entries (same loop as `ChannelRoute`, checking either route).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/ChannelScreen.kt ui/src/commonMain/kotlin/PostCard.kt ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
grep -q 'cachedChannelInfo' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'cachedTab' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'channelTab(' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'ScrollableTabRow' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'SubscribeDialog(' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'composable<RemotePlaylistRoute>' ui/src/commonMain/kotlin/App.kt
grep -q 'votePercent' ui/src/commonMain/kotlin/PostCard.kt
grep -q 'channel_tab_community' ui/src/commonMain/composeResources/values/strings_channel.xml
```

## Risks
- `PrimaryScrollableTabRow` needs a recent Material 3; if the project's version lacks it, use `ScrollableTabRow` (the grep accepts both).
- Tabs live inside the lazy grid (not pinned): simpler, and the header scrolls away with them. Pinning is out of scope.
- `produceState` sets the cached value and then suspends on the network; if the composition leaves, the call is cancelled. Do not swallow `CancellationException`.
- Do not edit `Media.kt`, `Components.kt`, `FeedScreen.kt`, `BrowseScreen.kt`, `PlayerScreen.kt` or `UiShots.kt` (siblings and 004.1 own them).
