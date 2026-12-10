# 0054: One bar pattern: filters as chips, View for layout, create actions as FABs

Status: accepted, 2026-11-23, partly superseded. Supersedes the View overlay of [0045](0045-feed-view-button-and-rail-card.md) and the Feed's supporting pane of [0046](0046-material3-adaptive-feed-first.md); refines [0052](0052-one-view-button-one-search-bar.md). Issue #123. The "+N" overflow chip presentation is superseded by [0152](0152-filter-icon-overflow-chip.md).

## Context
After ADR 0052 every screen had a View button, but the Feed's opened a pane with three tabs (Filter, Layout, Actions) and every other screen's opened only Layout, so the same button meant two things. Create actions sat in the bar as a + (a menu of three on Playlists, a single action on Groups) next to an import link, and destructive bulk actions (Clear history, Clear queue) sat in the bar in different places. Material 3 filters content with filter chips, puts a screen's primary create action in a FAB (a FAB menu for two to six related ones), and keeps rarer actions in the bar's overflow menu.

## Decision
- **Filters are chips.** The Feed's source filter is a filter chip with a menu (Source, with a check box per source, several at a time; the chip shows the one picked or a count) and Hide watched is a filter chip, both in the chip row beside groups and types. They go behind "+N" with the other chips on a narrow window.
- **View holds only the layout options** on every screen, the Feed included: the sheet or menu of ADR 0052. The Feed's supporting pane and its per-device shown/hidden setting are gone.
- **Bar order:** the screen's own actions, then View, then the overflow menu (More options, ⋮). Refresh all, Clear history, Clear played and Clear queue are in the overflow menu.
- **Create actions are FABs**, at the bottom end on the window margin, lifted over the floating mini-player: Playlists has a FAB menu (New playlist, New smart playlist, New folder, Add from link), Groups a FAB (New group). Lists leave room at their end so the last row scrolls clear of it.

## Alternatives
- **Keep the Feed's View pane and add the same tabs to every screen.** It would wrap ten screens in a supporting-pane scaffold for one Layout panel, and filters would stay one tap away instead of on screen.
- **The FAB in the navigation rail** on expanded windows. The rail is the app's, while these actions belong to one screen of the Library; a FAB in the content stays with its screen.

## Consequences
- A source filter or Hide watched is visible as a selected chip, so the View button needs no dot.
- Refresh all is one tap further away on the desktop, in the overflow menu.
