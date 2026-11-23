# 0048: Browse on Material's search bar, the player as a supporting pane

Status: accepted, 2026-11-22. Continues [0046](0046-material3-adaptive-feed-first.md) and [0047](0047-list-detail-library-settings-groups.md). Issues #109 (Browse), #110 (player).

## Context
Browse drew its own search: a pill field that moved into the app bar from rail width, and a hand-placed popup for past searches, suggestions and the source chips. The player picked its own layout: the side panel beside the video from 1200dp at 30% of the width, and below the details, capped at 480dp, under that.

## Decision
- **Browse search** follows Material's adaptive search: `AppBarWithSearch` with `rememberSearchBarState`, expanding to `ExpandedFullScreenSearchBar` on compact windows and to `ExpandedDockedSearchBar` from medium. Past searches, suggestions and the source chips are the expanded view's content; results fill the feed grid below once submitted. The source avatars stay in the field's leading slot, since Material has no scope picker, and arrow keys over the suggestions stay as a small key handler, since the library's field has no highlighted row.
- **Browse grid** is Material's feed layout: margins from the window class, columns from the pane width.
- **Player** is a `SupportingPaneScaffold`: the video, controls and details are the main pane; the side panel (comments, chapters, up next, queue) is the supporting pane, opened and closed through the navigator.
  - Two panes (expanded and up): the panel beside the video, 360dp by default, resized by a `VerticalDragHandle` snapping to 360, 480 or 640dp.
  - One pane: the panel levitates as a sheet under the video (`AdaptStrategy.Levitate(...).onlyIfSinglePane`), with no scrim, so the video's controls stay usable; it starts closed, and Back closes it before leaving the player. Reflow applies only to tabletop posture, and Hide would replace the main pane and drop the video surface.
  - Theater and fullscreen show the main pane only, in the same scaffold, so the one video surface survives.

## Alternatives
- **Keep Browse's own popup.** A second search widget beside the one Material ships.
- **The player panel below the details on phones, as before.** It is not one of the supporting pane's adapted states on a flat phone.

## Consequences
- Browse loses its title: the search bar is the top bar, as in Material.
- The player's panel moves beside the video from 840dp (was 1200dp), and Theater shows from 840dp too.
- On a phone, the panel is a sheet you open, where it used to be open below the details.
