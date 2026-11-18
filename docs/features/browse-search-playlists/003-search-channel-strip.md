---
id: 003.2
title: Channel strip above search results ("Channels", up to 20 avatars, "See all · N") and a channels-only view
wave: 003
depends_on: [002.1]
---

## Goal
Grill "Channels in search results". Channel chips leave the chip bar. Above the videos, a full-width "Channels" strip shows up to 20 round avatars with names (subscriptions whose name matches the query plus result creators, de-duplicated) and a "See all · N" button, then a divider, then the videos. "See all" switches the grid to a channels-only grid with larger avatars, a "Channels · N" header and "Back to videos". A new search goes back to videos.

## Scope
In: `BrowseScreen.kt` results area (replace `ChannelChips`), a new `SearchChannels.kt` holding the strip, the bubble and the pure channel list function, strings in every locale, a test.
Not in: the search field, scope, cache or the Explore bar (002.1, 003.1; do not touch `ExplorePane.kt`).

## Files
- `ui/src/commonMain/kotlin/SearchChannels.kt` (new)
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_search_channels.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_search_channels.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_search_channels.xml` (new)
- `ui/src/jvmTest/kotlin/SearchChannelsTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` ("Channels in search results"), `ui/src/commonMain/kotlin/BrowseScreen.kt` as left by 002.1 (`ChannelChips`, the results `when` with `MediaGrid`, `session.grid`, `searched`), `Components.kt` (`Avatar`, `Shell.openChannel`, `ChannelRoute`), `Media.kt` (`MediaGrid`, `GridLayout`, `sourcedItems`). Prototype for look only (Portuguese literals must not be copied): `git diff origin/dev...proto/browse-playlists -- ui/src/commonMain/kotlin/BrowseScreen.kt` (`searchChannels`, `ProtoChannelStrip`, `ProtoChannelBubble`, the `channelsOnly` branch). UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `SearchChannels.kt` (new):
   ```kotlin
   /** Subscriptions whose name contains [query] (ignoring case), then the results' creators; de-duplicated by (source, creator id), in that order. */
   internal fun searchChannels(items: List<SourcedItem>, subs: List<Subscription>, query: String): List<ChannelRoute>
   internal const val CHANNEL_STRIP_MAX = 20
   @Composable internal fun ChannelStrip(channels: List<ChannelRoute>, onSeeAll: () -> Unit)
   @Composable internal fun ChannelBubble(channel: ChannelRoute, size: Dp)
   ```
   An empty query matches no subscription (as today's `ChannelChips`).
   - `ChannelStrip`: a full-width `Column`: a `Row` (start padding `Spacing.gutter`, end `Spacing.sm`, top `Spacing.sm`) with `search_channels` in `titleMedium` (weight 1, `heading()` semantics) and `TextButton(onSeeAll) { search_channels_see_all(channels.size) }`; a `LazyRow` (horizontal content padding `Spacing.gutter`, spacing `Spacing.md`) of `ChannelBubble(it, 56.dp)` for the first `CHANNEL_STRIP_MAX`; then `HorizontalDivider` (top `Spacing.md`, bottom `Spacing.sm`).
   - `ChannelBubble`: a `Column` `size + 24.dp` wide, clipped `shapes.medium`, `clickable(role = Role.Button, onClickLabel = channel name)` opening `LocalShell.current.openChannel(channel)`, centred `Avatar(name, avatar, size)` and the name below (`labelMedium`, 2 lines, ellipsis, centred). Name = `channel.name ?: channel.creatorId`.
2. `BrowseScreen.kt`: delete `ChannelChips`. `val channels = list?.let { searchChannels(it, subs, searched) }.orEmpty()`; `var channelsOnly by remember(searched) { mutableStateOf(false) }` (a new search resets it). In the results `when`:
   - `channelsOnly` -> `MediaGrid(layout)`: a full-span header item (`Row`: `search_channels_count(channels.size)` in `titleMedium` weight 1, `TextButton({ channelsOnly = false }) { search_channels_back }`), then `items(channels, key = { "ch/${it.source}/${it.creatorId}" }) { ChannelBubble(it, 88.dp) }` (centred in its cell).
   - normal results `MediaGrid(layout, session.grid)`: when `channels` is not empty, first a full-span item `key = "channels"`, `contentType = "channels"` with `ChannelStrip(channels) { channelsOnly = true }`, then the existing `sourcedItems`, skeletons and "Load more" unchanged.
   Leave `browse_channels` in `strings_browse.xml` even if unused: 003.1 edits that file in this same wave, and an unused string is harmless.
3. Strings, new `strings_search_channels.xml` in `values`, `values-pt`, `values-zh`:
   - `search_channels`: "Channels" / "Canais" / "频道"
   - `search_channels_see_all`: "See all · %1$d" / "Ver todos · %1$d" / "查看全部 · %1$d"
   - `search_channels_count`: "Channels · %1$d" / "Canais · %1$d" / "频道 · %1$d"
   - `search_channels_back`: "Back to videos" / "Voltar aos vídeos" / "返回视频"
4. `SearchChannelsTest.kt` (ui): `searchChannels` puts a matching subscription first, drops a non-matching one, adds result creators in result order, de-duplicates a creator that is also a matching subscription, and returns nothing from subscriptions for an empty query. A compose test: `ChannelStrip` with 25 channels shows `search_channels_see_all` with 25, clicking it calls `onSeeAll`; clicking a bubble calls the test shell's `openChannel` (`testShell(openChannel = ...)`) with that channel.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SearchChannelsTest*' --tests '*StringResourcesTest*' --tests '*ScreensSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -q 'fun ChannelChips' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'ChannelStrip(' ui/src/commonMain/kotlin/BrowseScreen.kt
for l in values values-pt values-zh; do grep -q 'name="search_channels_see_all"' ui/src/commonMain/composeResources/$l/strings_search_channels.xml || exit 1; done
```

## Risks
- `ExplorePane.kt` is edited by 003.1 in this same wave: do not touch it, and do not change the `ExploreBar(...)` call in BrowseScreen.
- The strip is the grid's first item, so it scrolls away with the results and `session.grid`'s saved scroll still restores the same place after back navigation.
