# 0128: The shelf panes resize like every side pane, and a volume's cover opens its whole menu

Status: accepted, 2026-11-30. Issues #442, #443. Amends [0080](0080-comic-volume-shelf.md) (the shelf and the chosen volume's chapters as Material's list-detail panes) and [0088](0088-volumes-without-source-support-and-own-volumes.md) (a volume's menu).

## Context
From a medium pane the work page drew the shelf and the chosen volume's entries in a plain row, the shelf at 42% of the width. Every other pane pair on the page and in the app (the description pane beside it, the player's panel) is a supporting-pane scaffold that the user drags between [`SidePaneAnchors`](../../sharedUI/src/commonMain/kotlin/AdaptiveLayout.kt). A right click or long press on a volume's cover opened a menu with only View cover, while the volume's actions sat in the three-dots menu of the chosen volume's heading, so a volume had to be opened before it could be renamed or deleted.

## Decision
- The shelf is the main pane and the chosen volume's entries the supporting pane of `SidePaneScaffold`, with `PaneDragHandle` between them and the same anchors (360, 480, 640dp from the end). Until dragged the entries pane takes 58% of the page's main pane, the share it had. Material's directive gives a medium pane one partition, so the shelf asks for two, as it did before.
- A volume or season has one menu, drawn from both places: its three-dots button and a right click (desktop) or long press (touch) on its cover. It lists View cover, then, once the volumes are walked and the page can edit them, an own volume's Rename, Change chapters, Change cover and Delete, then Organize and New volume. The menu from a cover acts on that volume, chosen or not.
- The shelf has no reordering; if it gets one, it is an entry in this menu, not the gesture.

## Consequences
- The handle and its anchors behave the same on the work page's two pane pairs and in the player.
- The three-dots menu also offers View cover.
- A volume's dragged width resets when the page is left; it is not kept as a preference.

## Alternatives
- A proportional anchor list for the shelf: a second set of anchors where the issue asks for the same ones.
- Keeping View cover alone on the cover and the actions in the heading: the gesture users expect opens the full menu, as on every other item row.
