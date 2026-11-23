# 0052: One View button on every screen, one search bar layout

Status: accepted, 2026-11-23. Refines [0045](0045-feed-view-button-and-rail-card.md) ("other screens keep their own Layout action") and [0049](0049-search-and-top-app-bars.md). Issue #122.

## Context
Testing the Material 3 migration showed two inconsistencies between screens. Only the Feed had the View button: Browse, Subscriptions, History, Downloads, Playlists, a playlist, Channel, Creator, Groups and a remote playlist still had the grid/list Layout icon, which opened an `AlertDialog`. And `AppBarWithSearch` centres a 360dp field between the back arrow and the actions, so the field moved from screen to screen with the number of actions and the pane width (left of centre on the Feed, centred on Browse and Settings, right on History). On a phone it started 8dp in from the margin the chips and grid use, and in a narrow bar its placeholder wrapped onto two lines.

## Decision
- **One View button** (Tune icon, "View") on every screen with a layout choice. The Feed's opens its View pane (ADR 0046). On the other screens it opens the layout options: a `ModalBottomSheet` where the Feed's pane would levitate (below the expanded class), and from expanded a `DropdownMenu` under the button, as the item menu is. The options have only the Layout panel, under a "View" heading, so they have no tabs.
- **One search bar layout** (`SearchTopBar`) for Browse and every screen search: Material's `SearchBar` in our own row, starting on the window margin (after the back arrow when there is one), filling the bar up to Material's 720dp, with the actions at the end and their icons on the margin. The bar colour, the scroll behaviour and the expanded views are as before. The placeholder stays on one line.

## Alternatives
- **The View pane on every screen.** It would wrap ten screens, some already inside a list-detail pane, in a supporting-pane scaffold, for a panel that holds only grid/list and a column count.
- **Keep `AppBarWithSearch` and fill its slot.** The field still centres once the slot is wider than 720dp, so it would still move between screens on a wide window.

## Consequences
- The Layout dialog is gone; the layout options are a tap on View on every screen.
- On a wide window the search field sits on the left, under the start of the content, not in the middle of the bar.
