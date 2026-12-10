# 0157: A compact Feed shows its channels, and cards carry their avatar

Status: accepted, 2026-12-10. Issue #578. Extends [0135](0135-settings-grouped-by-intent.md) and [0091](0091-stored-thumbnail-sizes.md).

## Context
On compact windows the Feed goes from the top bar and filter chips straight to the grid, so following a channel's uploads means opening Subscriptions or a card. The card's `CardAvatar` is 28 dp, which reads small under a full-width video card.

## Decision
- On compact windows a horizontal strip above the grid shows the channels of the current feed, ordered by each channel's newest item, each a large avatar (Sizes.avatar, 40 dp) with a one-line name; an all entry ends the strip and opens Subscriptions.
- A tap filters the feed inline to that channel; a second tap clears it, and the selected channel is marked. A long press opens the channel.
- The strip follows the active filter: it is built from the items the feed already filtered, so a group or category narrows it too.
- `CardAvatar` on single-column cards uses `Sizes.avatar` (40 dp), so a channel's icon reads under a full-width mobile card, while multi-column cards and list rows keep 28 dp.

## Consequences
- A compact user reaches a channel's uploads and page from the Feed.
- The strip is one more row above the grid on compact windows only; desktop keeps its chips and grid.
- The inline filter is client-side on the loaded items; the pager's own filter and search still drive the fetch.
