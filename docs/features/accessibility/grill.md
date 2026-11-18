# Grill: accessibility

Request (pt-BR, paraphrased): add a high-contrast theme, make sure screen readers work across the app, add an option to disable animations; a top-bar button with the universal accessibility icon opens a dialog (same style as the grid/list layout dialog) with quick toggles; the same options also in Settings. Grid/list layout choice in every section where it makes sense (e.g. playlists), stored per section.

## Facts (from the repo)

- Per-screen layout exists: `core/src/commonMain/kotlin/library/FeedDensity.kt` (`LayoutScreen`: FEED, HISTORY, DOWNLOADS, BROWSE; `device.*` settings), UI in `ui/src/commonMain/kotlin/Media.kt` (`GridLayout`, `MediaGrid`, `LayoutAction`, `LayoutPanel`).
- Channel (`ChannelScreen.kt`) and remote playlist (`RemotePlaylistScreen.kt`) reuse `LayoutScreen.BROWSE`.
- Fixed layouts today: `PlaylistsSection.kt` (playlist cards in `GridCells.Adaptive(Sizes.playlistCard)`, playlist contents in `GridLayout(FeedDensity.LIST, ...)`), `LibraryScreen.kt` (Queue, LIST), `SubscriptionsScreen.kt` and `GroupsScreen.kt` (channel grids, `GridCells.Adaptive`).
- Theme: `ui/src/commonMain/kotlin/Theme.kt`, one dark scheme, `MotionScheme.expressive()`.
- Top bar: desktop `Header`/`HeaderRow` in `DesktopShell.kt`; per-screen `AppBar`/`BarAction` in `Components.kt`.

## Decisions

1. Layout per section, each stored separately: playlist list, local playlist contents, Subscriptions (channels), Groups; Channel and remote playlist get their own settings instead of sharing BROWSE (existing BROWSE value is the default for them). Library Queue stays list-only (reorderable).
2. High contrast: a dark variant, pure black background, white text, visible outlines on cards/buttons, accent meeting WCAG AAA (7:1). One on/off switch, not a theme picker.
3. Disable animations: default follows the system (Android "remove animations"/animator scale; desktop equivalent where one exists), user can override (system / on / off). When reduced: no transitions, layout animations or skeleton shimmer; motion scheme without spring overshoot.
4. Screen readers: audit and fix the whole UI (content descriptions, roles, headings, media cards merged into one node reading "title, channel, duration", focus order). No setting for it.
5. Accessibility button: universal accessibility icon in the desktop header next to Settings and in the Android screens' top bar. Opens a centred dialog like the layout dialog with high contrast and reduce animations. Same options in a new "Accessibility" section in Settings. No text-size option for now.
6. Storage: accessibility settings are synced (no `device.` prefix, included in backups); layout settings stay `device.*`.

## Assumptions

- Strings in both `values/strings.xml` and `values-pt/strings.xml` (and any other locale dirs present).
- Compose Desktop on Linux exposes little to AT-SPI; the screen-reader work targets correct Compose semantics (verified with semantics tests), not a Linux bridge.
- Animations are tested by unit/semantics tests, not by eye.
