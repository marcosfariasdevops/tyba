# Reader: what is left from the Mihon comparison

Tier A of the [comparison](../../research/mihon-reader-comparison.md) is in the reader (#155, [ADR 0069](../../adr/0069-image-sources-and-the-reader.md)). Chapter downloads (#144, #150, ADR 0079) and a real image source are done too. This is what is left, by tier.

## Tier B: next, on the reader as it is
- Wide pages on a compact window: **decision open**. Split in two halves (reads like a normal page; reuses the slice decoding) or rotate to fit (simpler, `graphicsLayer`). Split is recommended.
- Crop borders (paged and strips): a module with unit tests; a Skia pixel scan on desktop, `Bitmap` on Android.
- Page actions on right click or long press: save, share, copy (a platform interface like `PlayerPlatform`).
- Fullscreen (Android immersive; desktop `WindowMode`).
- Grayscale and invert (a Compose `ColorFilter` on the page); dim.
- Chapter bookmark from the top bar (check that `Bookmarks` accepts series entries).
- Tracking hook: "chapter finished" feeds tracking like an episode does.

## Tier C: own issues
- Download-ahead and delete-after-read for chapter downloads.
- Orientation lock and volume-key paging (Android only).
- Brightness (reuse `Levels`, ADR 0044).
- More tap-zone layouts (L-shaped, Kindle-like, edge, left/right) and a first-use overlay.
- Skip duplicate chapters (needs source data); skip filtered chapters (ADR 0026).
- Animated GIF and WebP on desktop; AVIF and JPEG XL (Skiko fails to decode them).
- Opening the previous chapter at its last page rather than where it was left.

## Skip
Reasons are in the comparison: WebGPU renderer, page-turn animations, e-ink flash, stretch and smart fit, RGBA colour filter, side slider, local archive reader, set as cover, vertical one-page-per-screen mode.
