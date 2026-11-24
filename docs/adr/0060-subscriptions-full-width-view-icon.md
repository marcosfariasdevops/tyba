# 0060: Subscriptions and Groups are full-width grids again; the View button pictures the layout

Status: accepted, 2026-11-23. Supersedes the Subscriptions part of [0059](0059-subscriptions-list-detail-header-panes.md) and the Groups part of [0047](0047-list-detail-library-settings-groups.md); refines [0052](0052-one-view-button-one-search-bar.md). Issue #132.

## Context
ADR 0059 made Subscriptions a list-detail layout: a 360dp list pane of subscriptions beside the opened channel. In use on a desktop window the owner found it hid most of the subscriptions (one narrow column of them, with the rest of the window given to a channel or a "pick a channel" placeholder), and the bar's actions sat right after the title, at the narrow pane's end, not at the window's. The View button's Tune icon also did not say what it changes.

## Decision
- **Subscriptions fills the window**: its grid (or list) takes the whole width, the bar's actions sit at the window's trailing edge, and a channel or media link (ADR 0071) opens as a page of its own, as it does from the Feed. Material's list-detail fits a list of short text rows whose detail is read beside it (Settings, Groups); a grid of avatars that the user browses is a page that opens other pages, like the Feed.
- **Groups too**: its grid of groups fills the window, and the group editor (or a new group) replaces it as a page with its Back arrow on every window; Back still asks before dropping a draft. The owner found its 360dp list pane as cramped as Subscriptions'.
- The page header beside the grid (`HeaderBeside`, ADR 0059) stays on Channel, Creator and Remote playlist.
- **The View button shows the current layout**: a grid icon while the page is a grid, a list icon while it is a list. The label stays "View", and the sheet or menu it opens is unchanged.

## Alternatives
- **Keep list-detail with a wider list pane.** Still splits the window for a page that is browsed, and keeps the placeholder pane on every visit.
- **List-detail only once a channel is opened.** Material's list-detail keeps both panes on an expanded window; a layout that appears on the first tap is not one of its canonical forms.

## Consequences
- On a wide window Subscriptions shows as many columns as the Feed, and Back from a channel returns to it.
- `paneKey`/`paneRoute`, `ListPaneWidth`/`ListPaneAnchors` and the "Pick a channel" and "Pick a group" texts are gone.
