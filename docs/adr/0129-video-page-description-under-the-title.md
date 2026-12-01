# 0129: The video page folds the description under the title; comments are the only content below

Status: accepted, 2026-11-30. Supersedes the Description | Comments group of [0058](0058-player-page-in-the-feed-frame.md) and the Details point of [0073](0073-player-back-in-the-video-bar.md); amends 0073's Compact height point. Issues #448, #445. The arrow's place in the Description point is amended by [0137](0137-description-arrow-ends-the-channel-row.md).

## Context
Under the video, Description and Comments were a connected button group over one card, so reading the comments meant a tap, and the description took the card by default even on videos where people come for the comments. Video apps fold the description under the title and keep the comments below it. On a phone in portrait the page also kept its padded, rounded frame around the video, while video apps fill the width.

## Decision
- **Description:** collapsed under the title, with an expand arrow at the right of the title (an icon button labelled Show or Hide description, with its state). It opens by itself only when the item is known to have no comments below: the source offers none, the item is live, or Settings > Distractions or the source's own switch turned them off. The user's pick holds for the item.
- **Comments:** the only content below the actions, under a Comments heading, with no tabs. The card shows a loading indicator until the source is known; it goes once the item is known to have none. An empty list says No comments.
- **Autoload off:** with Settings > Autoload > Comments off, a Load comments button holds their place and nothing loads until it is pressed, the first page included; later pages keep the Load more button. A busy source still does not hold back the first page once it is asked for.
- **Compact width:** a window under 600dp wide (a phone in portrait) drops the frame as a compact-height one does: no pane margins, no rounded corners, the video fills the width. Medium and expanded windows keep the frame.

## Alternatives
- **Keep the tabs, Comments first.** Still a tap to reach the description, and a second control language under the title.
- **Show a few lines of the description, then More.** Pushes the comments down on every video and duplicates the title block's height.

## Consequences
- The seek bar's comment heat has nothing to read while comment autoload is off until the comments are loaded.
- On a phone in portrait the video and details are wider by the frame's margins.
