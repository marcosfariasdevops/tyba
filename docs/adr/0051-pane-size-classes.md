# 0051: Pane size classes for content, pull to refresh on network lists

Status: accepted, 2026-11-22. Continues [0046](0046-material3-adaptive-feed-first.md) and [0048](0048-browse-search-and-player-supporting-pane.md). Issue #121.

## Context
ADR 0046 reads Material's window size class for screens that fill the window. Content that sits in a pane (Library's detail pane, a bookmark list, the player's control bar, a playlist header) still carried its own dp rules: 840 for now playing beside the Queue, 840 for the stats overview, 560/760/400/860 on the player bar, 560 on the bookmark header, 480 and 600 in the list and card layout.

## Decision
- **One helper**: `paneSizeClass(width)` classes a pane's or bar's own width with `WindowSizeClass.BREAKPOINTS_V2`, and `atLeastMedium`, `atLeastExpanded` and `atLeastLarge` read it, on a `WindowSizeClass` as on the window's info. A screen that fills the window keeps reading `LocalShell.current.window`; anything in a pane asks its own width. `paneAdaptiveInfo(width)` wraps the class so Material's directive calculators can be asked about a pane.
- **Migrated rules** (old to new):
  - Queue now-playing beside the queue: 840dp to expanded (840), same number; its nested `SupportingPaneScaffold` takes its directive from `paneAdaptiveInfo`, not the window. `Sizes.wideWindow` is gone.
  - Watch stats overview: 840dp to expanded.
  - Player control bar: narrow below 560dp to below medium (600); speed, quality and theater from 760dp to expanded (840); volume button from 400dp to medium (600); volume slider from 860dp to expanded (840).
  - `PlaylistHeader` decides `wide` from its own pane width (medium, 600), not from a parameter or the window; Bookmarks' 560dp is gone.
  - `GridLayout`: a list row becomes a card row from a column of medium width (was 480dp, `Sizes.listCardRow`), and a single card uses the large type from medium (was 600dp, `Sizes.largeCard`).
- **Kept as measurements**, not breakpoints: caps such as `formMax` and `textMax`, the grid's minimum card widths (`feedColumns` fits as many cards of at least 200dp as the width holds, as `GridCells.Adaptive` does), the post column minimum, the stats cells' `MIN_CELL`, and the bookmark row's artwork room.
- **Pull to refresh**: every screen whose data a network call can refresh wraps its list in `PullToRefreshBox` with the loading indicator the Feed uses, through the shared `RefreshBox`, and pulling calls the action the screen already has:
  - Subscriptions and Updates start a smart refresh round (`refreshLater`), shown while one runs.
  - A channel with tabs refetches the open tab (`ChannelTabs.refresh`); one that shows the stored feed refreshes its subscription. A creator refreshes its members' subscriptions.
  - A remote playlist reloads its first page; a synced playlist syncs; Browse results rerun the search.
  - Not added: History and Downloads (local data), the settings pages (an Extensions repo refresh sits inside a section of a shared scrolling page), and screens with an empty state, which does not scroll.

## Alternatives
- **Read the window class everywhere.** A detail pane of a wide window is still narrow when its list pane takes half; the window says expanded while the pane has room for compact.
- **Keep dp breakpoints named in `Sizes`.** They would drift from Material's and need their own tests.

## Consequences
- The player bar shows volume and the pickers on Material's boundaries: a bar between 400 and 600dp loses its volume button, and one between 760 and 840dp keeps speed and quality in the settings menu.
- A single-column list between 480 and 600dp shows edge-to-edge rows, not card rows.
- Pulling down on the refreshable screens refreshes them without opening the bar's menu.
