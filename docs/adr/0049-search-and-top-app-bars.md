# 0049: Screen searches on Material's search bar, top app bars that scroll

Status: accepted, 2026-11-22. Continues [0046](0046-material3-adaptive-feed-first.md) and [0048](0048-browse-search-and-player-supporting-pane.md). Issue #118.

## Context
Settings, History and the Feed drew their own search: a pill field in the bar from 600dp (a breakpoint of our own) and, below it, a bar-sized replacement with a back arrow. Every top app bar was static, and the pages named by their content (a channel, a creator, a playlist, a bookmarked item) used the same small bar as the top-level screens.

## Decision
- **Screen searches** are `AppBarWithSearch` as in Browse: a full-screen search view on a compact window and a docked dropdown from medium, chosen by the window class. `AppBar(search = ...)` draws it, in place of the title, with the filter chips row under it.
  - **Settings**: the expanded view holds the results, a list of rows; picking one opens its section and closes the view, and leaving the view drops the query. The categories and the open page no longer swap for the results.
  - **History and Feed** filter their own content, so the query applies as it is typed and the view holds no results of its own. The Feed's view offers "Search your sources" for the query, since the feed under a full-screen view cannot. On a compact window the filtered list shows once the view is closed (the search key or Back).
  - Escape in the field and Back close the view; the clear button empties the field.
- **Scrolling bars**: `AppBar` takes a `BarScroll` (`rememberBarScroll(kind)`), and the screen puts `Modifier.barScroll(scroll)` on its scrolling content or its parent. A small bar uses `enterAlwaysScrollBehavior`; a bar holding a search uses `enterAlwaysSearchBarScrollBehavior` (Material has no pinned variant for it).
- **Titled detail pages** (channel, creator, remote playlist, bookmark channel and item) use `MediumFlexibleTopAppBar`: the title is large under the bar and collapses on scroll (`exitUntilCollapsed`), up to two lines when long.
- Bar colours (surface on the rail, surfaceContainer otherwise) and the window margin insets stay as they were. `Sizes.searchPill`, `headerSearch`, `searchExpanded`, `appBar` and `header` go; the floating player's top limit reads `TopAppBarDefaults.TopAppBarExpandedHeight`.

## Alternatives
- **Keep the pill and the 600dp breakpoint.** A second search widget beside the one Browse and Material ship, with a breakpoint that is not a window class.
- **A pinned bar everywhere.** Throws away the room Material's scrolling bars give lists on a phone.

## Consequences
- Settings, History and the Feed lose their title in the bar; the search field names the screen.
- Typing in History or the Feed on a compact window no longer shows the filter under the field until the view closes.
- The bar of a main screen hides on scroll down and returns on scroll up.
