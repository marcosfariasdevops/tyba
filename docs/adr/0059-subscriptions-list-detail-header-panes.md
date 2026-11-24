# 0059: Subscriptions as list-detail, page headers as supporting panes

Status: accepted, 2026-11-23. Continues [0046](0046-material3-adaptive-feed-first.md), [0047](0047-list-detail-library-settings-groups.md) and [0051](0051-pane-size-classes.md). Issue #131.

## Context
Library, Settings, Groups, Bookmarks and the player followed Material's canonical layouts, but Subscriptions, Channel, Creator and Remote playlist still filled the window as single pages: a channel opened from Subscriptions replaced the list on every window, and a wide window showed a page's header as a band above its grid. The owner asked for the remaining screens to follow Material 3 Adaptive, keeping the collapsed rail (ADR 0057) and the Feed's View sheet or menu (ADR 0054).

## Decision
- **Subscriptions is Material's list-detail layout**, as Groups is: the subscriptions are the list pane (360dp, resizable on the same anchors as Groups), the channel or media link (ADR 0071) opened from it is the detail pane, driven by `rememberListDetailPaneScaffoldNavigator`.
  - Two panes: the opened entry shows beside the list, with no Back arrow of its own; the list marks it as selected; with nothing opened the detail pane says to pick a channel. Back closes the detail.
  - One pane: the detail replaces the list and keeps its Back arrow; Back returns to the list.
  - The pane's content key is a string made from the route (`paneKey`), so it is saved with the screen.
  - A channel opened anywhere else (the Feed, the player, a creator's member) is still a page of its own.
- **A page header is a supporting pane** (`HeaderBeside`) on Channel, Creator and Remote playlist: once the page's own width is expanded (840dp), the header (banner, about, buttons, filters) is a `SupportingPaneScaffold` supporting pane beside the grid, 360dp, resized on the player panel's anchors; narrower, it stays the grid's first row. The page's width decides, not the window's, since the page can be Subscriptions' detail pane (ADR 0051).
- **The channel header** reads its page's size class, not the window's, for whether its buttons sit beside the name.
- **Explore's error text** sits on the window margin, like the rest of the page.

## Alternatives
- **Keep pushing a channel page from Subscriptions.** It leaves the one list-detail pair in the app that does not use Material's layout.
- **Header always above the grid.** On a wide window it pushes the grid down by the header's height while the space beside it stays empty.

## Consequences
- On a wide window, opening a channel from Subscriptions no longer leaves the list, and the Back arrow there leaves Subscriptions.
- A channel, creator or remote playlist on a wide page shows its uploads from the top, with the about text on the trailing side.
- Crossing 840dp while resizing moves the header between the pane and the grid, and the grid's scroll position starts again.
