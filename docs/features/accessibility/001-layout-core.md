---
id: 001.2
title: Per-section layout settings in core and a section-aware layout dialog
wave: 001
depends_on: []
---

## Goal
Grill decision 1: each section stores its own grid/list layout. Add the new `LayoutScreen`s (playlists list, local playlist contents, Subscriptions, Groups, Channel, remote playlist) with their own `device.*` keys, card sizes and defaults; Channel and remote playlist fall back to the stored Browse value until set. Make the existing layout dialog size its column slider and labels per section, and move Channel and remote playlist onto their own settings.

## Scope
In: `FeedDensity.kt` (new entries, fallback, per-screen column helpers), its tests, `LayoutAction`/`LayoutPanel` in `Media.kt` taking the screen's card sizes, `ChannelScreen.kt` and `RemotePlaylistScreen.kt` switching from `BROWSE` to `CHANNEL` / `REMOTE_PLAYLIST`.
Not in: the playlists, Subscriptions and Groups screens (002.1). Library Queue stays list-only (grill 1). No new strings.

## Files
- `core/src/commonMain/kotlin/library/FeedDensity.kt`
- `core/src/commonTest/kotlin/library/FeedDensityTest.kt`
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`

## Steps
Context: read `AGENTS.md`, `docs/features/accessibility/grill.md` (decision 1, 6), `core/src/commonMain/kotlin/library/FeedDensity.kt`, `core/src/commonTest/kotlin/library/{FeedDensityTest.kt,TestLibrary.kt}`, `ui/src/commonMain/kotlin/Media.kt` (`GridLayout`, `LayoutAction`, `LayoutPanel`, `columnCount`), `ui/src/commonMain/kotlin/Theme.kt` (`Sizes.playlistCard` 300dp, `Sizes.channelCell` 120dp), `ChannelScreen.kt`, `RemotePlaylistScreen.kt`. `:core` uses explicit API mode (`public` on every public declaration). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `FeedDensity.kt`:
   - Constants: `PLAYLIST_AUTO_CARD_DP = 300`, `PLAYLIST_MIN_CARD_DP = 240`, `CHANNEL_AUTO_CARD_DP = 120`, `CHANNEL_MIN_CARD_DP = 100` (public const, beside the existing ones).
   - `maxColumns(list, widthDp, minCardDp: Int = FEED_MIN_CARD_DP)` and `feedColumns(density, widthDp, autoCardDp: Int = FEED_AUTO_CARD_DP, minCardDp: Int = FEED_MIN_CARD_DP)`: grid mode uses the passed sizes; list mode is unchanged. Existing callers keep their behaviour.
   - `LayoutScreen(setting, default, autoCardDp: Int = FEED_AUTO_CARD_DP, minCardDp: Int = FEED_MIN_CARD_DP)` with the existing four plus:
     `CHANNEL("device.channel.density", AUTO)`, `REMOTE_PLAYLIST("device.remotePlaylist.density", AUTO)`, `PLAYLISTS("device.playlists.density", AUTO, PLAYLIST_AUTO_CARD_DP, PLAYLIST_MIN_CARD_DP)`, `PLAYLIST("device.playlist.density", LIST)` (today's fixed list), `SUBSCRIPTIONS("device.subscriptions.density", AUTO, CHANNEL_AUTO_CARD_DP, CHANNEL_MIN_CARD_DP)`, `GROUPS("device.groups.density", AUTO, PLAYLIST_AUTO_CARD_DP, PLAYLIST_MIN_CARD_DP)`.
   - `public val fallback: LayoutScreen? get() = when (this) { CHANNEL, REMOTE_PLAYLIST -> BROWSE; else -> null }` with a `// why:` (grill 1: the existing Browse value is their default).
   - `public fun LayoutScreen.columnsFor(density: FeedDensity, widthDp: Int): Int = feedColumns(density, widthDp, autoCardDp, minCardDp)` and `public fun LayoutScreen.maxColumnsFor(list: Boolean, widthDp: Int): Int = maxColumns(list, widthDp, minCardDp)`.
   - `Library.density(screen)`: with no fallback as today; with one, `combine(observe(screen.setting), observe(fallback.setting)) { own, fb -> if (own != null) parseFeedDensity(own, screen.default) else parseFeedDensity(fb, fallback.default) }`.
2. `FeedDensityTest.kt` (add; keep existing tests unchanged and passing): every `LayoutScreen.setting` starts with `device.` and all are distinct; `PLAYLIST.default == LIST`; `CHANNEL` follows a stored `BROWSE` value (`setDensity(BROWSE, LIST)` → `density(CHANNEL).first() == LIST`) until `setDensity(CHANNEL, AUTO)`, after which BROWSE changes no longer affect it, and BROWSE itself is unchanged; `REMOTE_PLAYLIST` likewise; `SUBSCRIPTIONS.columnsFor(AUTO, 411) == 3`, `PLAYLISTS.columnsFor(AUTO, 1360) == 4`, `PLAYLISTS.maxColumnsFor(false, 1360) == 5`, `FEED.columnsFor(d, w) == feedColumns(d, w)` for a few values. Use `testLibrary()` and `runTest` as `DownloadSettingsTest` does.
3. `Media.kt`: `LayoutPanel(screen: LayoutScreen, d, w, set)`; inside, `feedColumns(d, w)` → `screen.columnsFor(d, w)` and `maxColumns(d.list, w)` → `screen.maxColumnsFor(d.list, w)`; `LayoutAction`'s button text uses `screen.columnsFor(d, w)` too. `GridLayout` is unchanged (media sizes).
4. `ChannelScreen.kt`: both `LayoutScreen.BROWSE` uses → `LayoutScreen.CHANNEL`. `RemotePlaylistScreen.kt`: both → `LayoutScreen.REMOTE_PLAYLIST`. `BrowseScreen.kt` keeps `BROWSE`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*FeedDensityTest*' :core:compileAndroidMain
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'LayoutScreen.CHANNEL' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'LayoutScreen.REMOTE_PLAYLIST' ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
! grep -n 'LayoutScreen.BROWSE' ui/src/commonMain/kotlin/ChannelScreen.kt ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
grep -q 'maxColumnsFor' ui/src/commonMain/kotlin/Media.kt
```

## Risks
- Keep the enum entry order: new entries go after `BROWSE` (nothing persists ordinals, but tests and readers expect the old four first).
- `combine` emits only once both flows emitted; Room's `observe` emits immediately, so the first value is not delayed.
- Do not edit `Theme.kt`, `App.kt` or `ui/build.gradle.kts` (001.1 owns them in this wave).
