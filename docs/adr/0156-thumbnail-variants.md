# 0156: A thumbnail has distinct variants, not only several sizes

Status: accepted, 2026-12-10. Issue #581. Extends [0002](0002-extension-format.md), [0081](0081-custom-covers.md) and [0091](0091-stored-thumbnail-sizes.md).

## Context
[ADR 0091](0091-stored-thumbnail-sizes.md) stores several resolutions of one thumbnail (`Item.thumbnails`), not several distinct thumbnail variants of the same video, such as YouTube's A/B-tested `maxres1`/`maxres2`/`maxres3` (the losing ones disappear once the test ends). The user cannot inspect the variants, pin a preferred one, or keep them after the source drops them.

## Decision
- `:extension-api` bumps to `1.38.0` with an additive `thumbnailVariants: List<ThumbnailVariant>` on `Item`. A `ThumbnailVariant` has an `id`, its [`images`][SizedImage] resolutions, and an optional `label`. `thumbnail` and `thumbnails` stay the primary image and the fallback.
- The feed cache stores the variants in a JSON column on `feed_items` beside `thumbnails`, under ADR 0091's backup and sync rules (the table syncs as the feed and is left out of backups because the next refresh refetches it).
- An item menu opens a thumbnail viewer modelled on `CoverViewer` ([ADR 0081](0081-custom-covers.md)): it browses the source's variants plus DeArrow's when that integration is on, and lets the user pin one. The pin is a device choice; the chosen image's bytes are kept on the device like `custom_covers`, so a pinned losing variant survives the source dropping it.
- A setting under Settings › Downloads & data opts into saving every variant's image file, for items kept offline.

## Consequences
- An extension that sends no variants keeps working: `thumbnail`/`thumbnails` remain the single image.
- Variants are fetched from the source, so a refresh can add or remove them; only a pinned image is kept once the source forgets it.
- The chooser is per item and per device: pins are not synced.

## Alternatives
- **More entries in `thumbnails`.** That list means resolutions of one image; mixing variants in would make the size picker choose a different picture.
- **Storing the bytes of every variant always.** It would fill the device with images the user never sees; the opt-in setting keeps that a choice.
