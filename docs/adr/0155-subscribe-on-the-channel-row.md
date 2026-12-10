# 0155: The channel row carries the subscribe control before the description arrow

Status: accepted, 2026-12-10. Issue #576. Amends [0137](0137-description-arrow-ends-the-channel-row.md).

## Context
[ADR 0137](0137-description-arrow-ends-the-channel-row.md) put the description's expand/collapse arrow at the end of the video page's channel row. Subscribing or unsubscribing still meant opening the channel page, which leaves the video and loses the player.

## Decision
- The video page's channel row shows a Subscribe button (`FilledTonalButton`) immediately before the description arrow while the channel is not followed, opening the same `SubscribeDialog` (with its group picker) as the channel page.
- Once followed it shows an Unsubscribe `OutlinedButton` that opens the unsubscribe confirmation.
- When the item credits more than one channel (a collaboration or a linked copy, [ADR 0154](0154-multi-creator-items.md)), the control opens the channel list, whose rows subscribe or unsubscribe each channel on its own source.
- The rest of the row stays one link to the channel (or to the channel list when there are several), and the control sits in the trailing slot beside the arrow.

## Consequences
- A user follows or leaves a channel without leaving the video.
- The trailing slot carries a button as well as the arrow, so on a narrow window the row keeps its facts to one line.
- The subscribe control reflects the primary channel of a single-channel item; a multi-channel item defers the choice to the channel list.
