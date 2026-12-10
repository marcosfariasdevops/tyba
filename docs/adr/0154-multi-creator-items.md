# 0154: Multi-creator items and one channel list dialog

Status: accepted, 2026-12-10. Issue #577. Extends [0002](0002-extension-format.md) and [0071](0071-media-links.md).

## Context
`Item.creator` and `Post.creator` model one `CreatorRef`, but a source can credit two or more channels on one collaboration video or community post. Independently, tyba already shows one copy of an item that appears on several linked or subscribed channels and sources ([ADR 0040](0040-linked-creator-matching.md), [ADR 0071](0071-media-links.md)), so one item can belong to several channels. Opening the single `creator` is wrong for both.

## Decision
- `:extension-api` bumps to `1.37.0` with an additive `creators: List<CreatorRef> = emptyList()` on `Item` and `Post`. `creator` stays the primary channel and the fallback for an older extension or host.
- The host carries `creators` on `Detail`, `PlayItem` and the stored feed row, and merges the source's co-authors with the channels an item is a copy on (the feed's copy groups), deduplicated by source and creator id.
- A label for several channels reads `First & Second` for two and `First +N` for more.
- When an item or post has two or more channels, its channel target opens an `AdaptiveDialog` listing each channel: avatar, name, a source badge when the channels span sources, a tap that opens the channel, and a Subscribe/Unsubscribe action per channel. A single channel keeps the direct tap.
- Feed cards and rows, `PostCard`, the item menus and the video page's channel row all use the same target and dialog.

## Consequences
- An extension that does not send `creators` keeps working; a collaboration it does not report still shows its single `creator`.
- The copy channels come from the media links a device knows, so two devices can list a different set until they sync.
- A single-channel item behaves exactly as before.

## Alternatives
- **A join table of item channels.** The channels are derived from the item's `creators` and the precomputed copy groups; a second table would duplicate that and need its own sync.
- **A dialog on every tap.** A one-channel item needs no choice; the dialog only appears when there is one.
