---
id: 002.1
title: Channel page and creator links everywhere (feed, history, downloads, queue, player, subscriptions)
wave: 002
depends_on: [001.1, 001.2, 001.5]
---

## Goal
Grill Q7: clicking a creator name anywhere opens a channel page: banner, avatar, name, subscriber count, description, Subscribe/Unsubscribe, and a paged uploads grid via `creator()` + `uploads()`. Sources without `CREATOR` show that channel's local feed items instead. This plan also adds the generic source `badge` slot to the shared media card/row, which 003.2 uses for search results.

## Scope
In: the channel route and screen, `Shell.openChannel`, creator links in the shared media card/row and the item menu, the player's creator name, subscription cards, the `badge` parameter.
Not in: Browse (003.2 adds the channel chips and source badges there; Browse results already get creator links through `Media.kt`), playlists, docs (003.2 updates `navigation.md`).

## Files
- `ui/src/commonMain/kotlin/ChannelScreen.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_channel.xml` (new)
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/build.gradle.kts`

## Steps
Context (merged before this wave): `core/.../library/Channel.kt` (001.5: `ChannelInfo`, `channelInfo`, `channelUploads`, `localChannelItems`, `subscription`, `unsubscribe`, `supportsCreator`); `Library.subscribe(source, CreatorRef)` in `Browse.kt`; `Item.toPlayItem(source)`, `FeedItem.toPlayItem()`. Read `AGENTS.md`, `App.kt` (routes, `select`, `switchTo`, the `Shell(...)` construction, the `player.expanded` overlay), `Components.kt` (`Shell`, `AppBar`, `Avatar`, `ConfirmDialog`, `EmptyState`), `Media.kt` (`Thumbnail`, `ItemMenu`, `MediaCard`, `MediaRow`, `MediaEntry`, `MediaGrid`, `sectionHeader`/`sectionNote`), `BrowseScreen.kt` (paging with a "Load more" button, `LinearWavyProgressIndicator`), `SubscriptionsScreen.kt` (card grid, its `DropdownMenu`, the unsubscribe `ConfirmDialog` and `subs_unsub_*` strings) and `player/PlayerScreen.kt` (`Details`). Navigation is `org.jetbrains.androidx.navigation:navigation-compose` 2.10 (type-safe routes). All text from compose resources (strings may be reused across files). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `ui/build.gradle.kts`: add `alias(libs.plugins.kotlin.serialization)` to `plugins` (already declared in the root build) for the typed route.
2. `strings_channel.xml` (keys prefixed `channel_`): `channel_subscribers` = `%1$s subscribers`, `channel_subscribe` = `Subscribe`, `channel_unsubscribe` = `Unsubscribe`, `channel_uploads` = `Uploads`, `channel_local_note` = `This source has no channel page. Showing videos from your feed.`, `channel_failed` = `Could not load the channel: %1$s`, `channel_empty` = `No videos yet`, `channel_open` = `Go to channel`, `channel_load_more` = `Load more`, `channel_show_more` = `Show more`, `channel_show_less` = `Show less`.
3. `ChannelScreen.kt`:
   - `@Serializable internal data class ChannelRoute(val source: String, val creatorId: String, val name: String? = null, val avatar: String? = null)`.
   - `internal fun compactCount(n: Long): String`: `999` → `"999"`, `1_200` → `"1.2K"`, `3_000_000` → `"3M"` (one decimal, `.0` dropped).
   - `@Composable fun ChannelScreen(library: Library, route: ChannelRoute, onBack: () -> Unit)`: `info` by `produceState<ChannelInfo?>(null, route) { value = library.channelInfo(route.source, route.creatorId, route.name) }`; `sub` from `library.subscription(...)`; uploads state like Browse (`items`, `cursor`, `loading`, `error`) loaded once `info?.hasUploads == true`; otherwise `localChannelItems(...)` mapped with `toPlayItem()`. `AppBar(info?.name ?: route.name.orEmpty(), onBack = onBack) { LayoutAction(library, LayoutScreen.BROWSE, density, width) }` (reuses the Browse layout setting). One `MediaGrid` whose first item (full span, key `"header"`) is the header: banner `AsyncImage` (`fillMaxWidth`, `heightIn(max = 180.dp)`, `ContentScale.Crop`, rounded `MaterialTheme.shapes.large`) when present; a `Row` with `Avatar(name, avatar ?: route.avatar, Sizes.avatarLarge)`, a `Column` with the name (`headlineSmall`), `channel_subscribers` with `compactCount` when known, and the source name (installed extension name, `source_rss` for RSS); the Subscribe button (`FilledTonalButton`, calls `library.subscribe(source, CreatorRef(creatorId, name, avatar))`) or Unsubscribe (`OutlinedButton`, opens the same `ConfirmDialog` as `SubscriptionsScreen` with `subs_unsub_title`/`subs_unsub_body`, then `library.unsubscribe`); the description (3 lines, `channel_show_more`/`channel_show_less` toggle); `channel_failed` in `error` colour when `info.error != null`; `channel_local_note` when not `hasUploads`. Then `sectionHeader("uploads", layout) { channel_uploads }`, skeletons while loading the first page, `EmptyState(channel_empty)` when there are none, the items as `MediaEntry(play, { player.open(play) }, layout, meta = relative time only, creatorLink = false)`, and a `channel_load_more` button while a cursor remains (as in Browse). Content is centred and capped like the other grids (`MediaGrid` handles it).
4. `Components.kt`: `Shell` gets a constructor parameter `val openChannel: (ChannelRoute) -> Unit`.
5. `App.kt`:
   - `composable<ChannelRoute> { entry -> ChannelScreen(library, entry.toRoute(), onBack = back) }` in the `NavHost`.
   - `Shell(..., openChannel = { r -> player.expanded = false; nav.navigate(r) })`.
   - `select(d)`: first pop every channel entry on top (`while (nav.currentBackStackEntry?.destination?.hasRoute<ChannelRoute>() == true) nav.popBackStack()`), then the existing logic; otherwise `restoreState` would bring the channel page back when switching destinations.
6. `Media.kt`:
   - `@Composable internal fun creatorLink(item: PlayItem): (() -> Unit)?` = null when `item.creatorId == null`, else `{ LocalShell.current.openChannel(ChannelRoute(item.source, id, item.creatorName)) }` (read the local outside the lambda).
   - `MediaCard`, `MediaRow`, `MediaEntry`: new parameter `creatorLink: Boolean = true`. When true and `creatorLink(item)` is non-null, the meta `Text` gets `Modifier.clickable(onClickLabel = channel_open) { ... }` (a separate click target from the card's own click).
   - `ItemMenu`: new parameter `creatorLink: Boolean = true`; when true and the item has a creator, a first shared entry `channel_open` (`Icons.Default.AccountCircle`) before Play next, so compact cards without a meta line can still reach the channel. Pass it through from card/row.
   - `Thumbnail`, `MediaCard`, `MediaRow`, `MediaEntry`: new parameter `badge: String? = null`; `Thumbnail` draws it as a text `Badge(Alignment.TopStart)` (`labelSmall`, `OnScrim`); when `watched` is also set, both sit in one `Row` at `TopStart`, the badge first. Nothing passes it yet (003.2 will).
7. `SubscriptionsScreen.kt`: a card's click opens the channel (`shell.openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar))`); its menu opens on long-press and right-click (`combinedClickable(onLongClick = ...)` plus the secondary-button `pointerInput` pattern from `Media.kt`'s `mediaGestures`). Menu entries unchanged.
8. `PlayerScreen.kt` `Details`: the creator name becomes a link (same `creatorLink(n.item)`, `clickable`, `primary` colour); `openChannel` already collapses the player.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/ChannelScreen.kt ui/src/commonMain/kotlin/Media.kt ui/src/commonMain/kotlin/SubscriptionsScreen.kt ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'composable<ChannelRoute>' ui/src/commonMain/kotlin/App.kt
grep -q 'openChannel' ui/src/commonMain/kotlin/Components.kt
grep -q 'channelUploads' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'localChannelItems' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'badge: String?' ui/src/commonMain/kotlin/Media.kt
grep -q 'openChannel' ui/src/commonMain/kotlin/SubscriptionsScreen.kt
grep -q 'creatorLink' ui/src/commonMain/kotlin/player/PlayerScreen.kt
```

## Risks
- If the serialization plugin does not apply cleanly to `:ui`, fall back to a string route `channel/{key}` with the `ChannelRoute` values kept in a `rememberSaveable` map in `App.kt`; keep `Shell.openChannel(ChannelRoute)` unchanged so 003.2 is unaffected.
- `LocalShell` has no default: every `MediaCard`/`MediaRow` is inside `App`'s provider (including `QueuePanel` in the player); `UiShots` renders the real `App`, so it is covered.
- A click on the meta line must not also trigger the card's play click; give it its own `clickable` (it consumes the press).
- `PlayerScreen.kt` was rewritten by 001.2; change only `Details`.
