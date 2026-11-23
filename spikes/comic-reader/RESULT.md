# Spike result: a comic reader in Compose Multiplatform

**Verdict: zoomimage for the paged modes, our own code for the vertical mode.** `io.github.panpf.zoomimage:zoomimage-compose-coil3` 1.7.0 (Apache-2.0) with Coil 3.6.3 and Compose Foundation's `HorizontalPager` passes every paged case on JVM desktop: one page or a spread, left to right and right to left. The vertical (webtoon) mode needs two pieces of our own: zoom that keeps the list scrolling, and slicing of tall strips.

Run date: 2026-11-23, Fedora 45 VM, JVM desktop only. Android was not run (no device or emulator here).

## How it runs
- `./fixtures.sh` writes the pages to `build/fixtures` with ImageMagick and ffmpeg: six portrait pages (1000x1500), one double-page scan (2000x1500), an 800x30000 strip, one page per format, and an animated GIF.
- `../../gradlew test` runs `src/test/kotlin/SpikeTest.kt` through the Compose test driver, with one JVM per case so the RSS numbers are separate. The images come over HTTP from a local server that answers 403 without the source's `Referer`, so every case also exercises Coil's network path with headers.
- `../../gradlew run --args="spreads rtl"` (or `vertical`) opens the same reader in a window for a manual look.
- Every case prints `SPIKE …` lines. The last run is in `evidence/run.log`.

## Results

| Case | Result | Evidence |
|---|---|---|
| Paged, phone (400x800), left to right | **PASS** | a swipe moves to the next page; double tap zooms to 3x; a short swipe while zoomed pans the image, and after 2 more swipes the pan hits the edge and the pager takes over |
| Paged, phone, right to left (`reverseLayout`) | **PASS** | same, with the swipe direction reversed |
| Spread, wide (1400x900), left to right and right to left | **PASS** | two pages in a `Row` inside `Modifier.zoom(zoomableState, userSetupContentSize = true)` zoom and pan as one image, and hand off to the pager the same way |
| Pairing (pure function) | **PASS** | with "first page alone", `[P1] [P2 P3] [SPREAD] [P4 P5]`: the cover and the wide scan stand alone. Without it: `[P1 P2] [P3] [SPREAD] [P4 P5]` |
| Mouse wheel | **PASS** | `ZoomImage` adds `mouseZoom` itself: the wheel zooms (1.12x per 3 notches) and zooms back out |
| Formats on desktop (Skia, Skiko 0.150.2) | JPEG, PNG, WebP, GIF: **decode**. AVIF, JPEG XL: **fail** (`Image::makeFromEncoded`) | animated GIF decodes to its first frame (`BitmapImage`), as Coil's docs say: animation is Android only |
| Headers | **PASS** | `NetworkHeaders` with `Referer` gets every image; without it the server answers 403 and Coil returns `ErrorResult` |
| Tall strip as one `AsyncImage` in a `LazyColumn` | **FAIL** | Coil caps the decode at 4096 px: 800x30000 becomes **109x4096**, stretched to the column's width (unreadable) |
| Tall strip in `CoilZoomAsyncImage` with `ReadMode` | works, heavy | fills the width at the top, scrolls, 50 tiles at sampleSize 1. RSS +244 MB in its own JVM. On desktop, zoomimage's `SkiaRegionDecoder` decodes the **whole** image once and crops tiles from it, so this is not real region decoding there (on Android it uses `BitmapRegionDecoder`) |
| Vertical column wrapped in `Modifier.zoom` | **FAIL** for the mode | the list scrolls at 1x, and double tap zooms to 3x, but once zoomed a vertical swipe pans the zoom instead of scrolling the list |

## Findings that change the plan

1. **zoomimage must run on the Swing event thread** on desktop (`requiredMainThread` checks `SwingUtilities.isEventDispatchThread`). The App does, but the Compose test driver does not. The spike runs each case on the EDT and waits with an AWT `SecondaryLoop`, so Coil's results still arrive. verify-tyba's journey driver needs the same, or a reader journey throws `This method must be executed in the UI thread` on the first tap.
2. **Vertical mode is our own code.** Zoom is a `graphicsLayer` scale on the column. A horizontal drag pans within the zoomed width. A vertical drag (divided by the scale) goes to the `LazyListState`, so the list keeps scrolling. Double tap and the wheel set the scale. No library seen does this for a `LazyColumn`, and Modifier.zoom from zoomimage captures the vertical pan.
3. **Tall pages are sliced.** A page taller than about 2.5x its width is split into slices of at most 4096 px, each an item in the column. Each slice is decoded at the column width, through a Coil `Decoder`, or a `Transformation` with `maxBitmapSize` raised. This keeps the image sharp, under texture limits on Android and out of one 90 MB bitmap. It goes in its own small module with unit tests on the slice math.
4. **AVIF and JPEG XL do not decode on desktop.** The reader shows "This image format is not supported here" on that page. A source can be asked for JPEG or WebP through its own settings. Re-check when Skiko moves past 0.150.2.
5. **Animated images show their first frame on desktop.** That is acceptable for comics.

## Not covered
- Android (BitmapRegionDecoder subsampling, pinch, `HorizontalPager` handoff on a real touchscreen). Check it on a device in the reader step.
- Pinch on desktop: Compose desktop has no multi-touch. Double tap, the wheel and the keyboard (`ZoomKeyHandler`, not tested here) cover zoom there.
- Preloading, memory over a whole chapter, and the page-count hint for the slider.
