# Mihon reader vs Tyba's planned reader (issue #144)

Question: what does Mihon's reader do, how do its features group, and where does the reader planned in [ADR 0069](../adr/0069-image-sources-and-the-reader.md) fall short of it, or go beyond it?

Date: 2026-11-24. Status: research for #144. Tier A was built in #155 (see the amendment in ADR 0069); what is left is in [deferred](../features/reader-mihon/deferred.md). Items marked **[inferred]** come from names and structure, not from reading the code that runs them.

Sources: the reader code of `mihonapp/mihon` (`main`, 2026-11-24): `ui/reader/setting/ReaderPreferences.kt`, `ReadingMode.kt`, `ReaderOrientation.kt`, `ReaderViewModel.kt`, `ReaderActivity.kt`, `viewer/pager`, `viewer/webtoon`, `viewer/navigation`, `viewer/webgpu`, `loader/HttpPageLoader.kt`, and `presentation/reader` (settings pages, app bars, chapter transition, page actions). Read for what it does; nothing is copied. Mihon's LICENSE is Apache-2.0 ([AGENTS.md](../../AGENTS.md) lists it with GPL apps; that line is inaccurate, and it changes nothing here because no code is taken).

"Tyba" below means ADR 0069, the plan (`.mstack/plans/144-*`) and the spike ([RESULT](../../spikes/comic-reader/RESULT.md)). At the time, the reader screen was not built yet.

## Verdict

- The core is covered: paged left-to-right and right-to-left, a vertical strip, per-work mode with an app default, zoom, preload, next chapter, progress as a page.
- Tyba goes beyond Mihon on: one Compose reader for desktop and Android, two-page spreads chosen by window size class, request headers per chapter and the app's proxy and DNS-over-HTTPS for images, keyboard and wheel on desktop, a reading-mode hint from the source.
- Mihon has about twenty things the plan lacks. Eight are cheap and shape the first version (Tier A below); a few more fit the same issue later (Tier B); the rest belong to other issues or are not worth it.

## 1. Mihon's reader, by area

### Reading modes
- Five viewers: left to right, right to left, vertical (paged, top to bottom), webtoon (continuous strip), continuous vertical (strip with gaps). App default (right to left), then one choice per series.
- Orientation: free, portrait, landscape, locked portrait, locked landscape, reverse portrait. App default, then one choice per series. Android only.
- An opt-in "high quality renderer" (WebGPU) replaces all five viewers; see the last area.

### Navigation and input
- Tap zones: six layouts (default, L-shaped, Kindle-like, edge, left/right, disabled), chosen separately for paged and strips, each invertible (none, horizontal, vertical, both). A zone overlay shows to new users and can show on start.
- Volume keys turn pages (can be inverted). Long press opens the page actions.
- In strips a tap scrolls about three quarters of a screen. A side slider (the "vertical navigator", with side and height settings) jumps within a strip.
- Pager: `offscreenPageLimit = 1`; moving forward or back follows the reading direction.

### Zoom and fit
- Fit: screen, stretch, width, height, original size, smart fit. Zoom start: automatic, left, right, centre.
- Landscape zoom: a wide page fills the screen height and starts at the reading side. Navigate to pan: taps pan a zoomed page before they turn it.
- Crop borders, for paged and for strips separately. Double tap zoom, its animation speed, "disable zoom out" for strips, side padding for strips (0 to 25).
- Zoom is bounded (about 5x of the fitted scale, double tap about 2x) and tiled by a subsampling view.

### Wide pages
- Split a wide page into two pages, in reading order, optionally inverted (paged), or into two stacked halves (strips).
- Rotate a wide page to fit, optionally the other way.
- Only the opt-in WebGPU viewer has a "dual page view" (never, always, wide): two pages side by side.

### Chapter flow
- A transition page between chapters: the chapter just finished and the next one (or the previous and the current), a "no next chapter" end, a warning with the count of missing chapters when the numbers skip, a downloaded mark. It can always show.
- Moving between chapters can skip chapters already read, filtered out, or duplicates.
- Preloads the next chapter; loads ahead only on Wi-Fi (setting). Can download ahead while reading and delete a chapter after it is read.

### Loading
- Pages from the network (a queue that loads in rolling chunks around the current page, retries a failed page, re-queues a page evicted from the cache), from downloaded chapters, from an archive, a folder or an EPUB.
- The page list is cached so a reopened chapter starts faster.

### Chrome
- Top bar: series and chapter, chapter bookmark, chapter URL **[inferred]**. Bottom bar: previous and next chapter around a page slider (swapped in right to left), buttons for reading mode, orientation, crop borders and settings. A page number shows while the bars are hidden (setting).
- A settings sheet with three pages: reading mode, general, colour filter. A threshold decides how far scrolling hides the bars **[inferred]**.

### Display and system
- Fullscreen, draw under the display cutout, keep screen on, reader background (white, black, gray, automatic), show the reading mode on open.
- Page transitions on or off. Flash on page change for e-ink (duration, every N pages, black, white or both).

### Colour
- Custom brightness (from below the system minimum, with a dimming overlay, to full), an RGBA colour filter with blend modes, grayscale, inverted colours.

### Page actions (long press)
- Save to a folder (optionally one per series), share, copy to the clipboard, set as the series cover.

### Progress and integrations
- Progress saved per page; a chapter is read at its last page; history records reading time; the chapter read updates linked trackers; chapters can be bookmarked.

### Experimental renderer (WebGPU, Android)
- User-supplied image and tile shaders with parameters, choice of upscaler and downscaler, twelve page-turn animations, a dual-page view, cutout handling, "fast rendering only", "hold until final", strip minimum width and gap. About 84 KB in one file.

## 2. Comparison

Verdicts: **Covered** (the plan does it), **Tyba only**, **A** (add to the first reader), **B** (same issue, after the reader works), **C** (own issue), **Skip** (with the reason).

| Area | Feature | Mihon | Tyba plan | Verdict |
|---|---|---|---|---|
| Modes | Paged LTR and RTL | yes | yes (`HorizontalPager`, `reverseLayout`) | Covered |
| Modes | Continuous strip, with and without gap | two modes | one mode, gap none/small/large | Covered |
| Modes | Vertical, one page per screen | yes | no | Skip: rarely used, strip plus paged cover it |
| Modes | Mode per work, app default | yes | yes, plus the source's `readingMode` hint | Covered; hint is Tyba only |
| Modes | Orientation lock | yes (Android) | no | C: Android only, own small step |
| Layout | Two pages side by side by window size | WebGPU only | yes, with first page alone, pages per screen | Tyba only |
| Layout | Wide page | split or rotate | stands alone | B: see wide pages |
| Input | Tap zones | six layouts, invert | edge taps, follow direction | A: invert and "off"; C: other layouts |
| Input | Keys and mouse wheel | no | yes (desktop) | Tyba only |
| Input | Volume keys | yes | no | C: Android only |
| Input | Tap or space scrolls a strip | yes | not stated | A: scroll by about 3/4 of the viewport |
| Input | Long press / right click page actions | yes | no | B |
| Input | Side slider in strips | yes | bottom bar slider | Skip |
| Input | Tap-zone overlay on first use | yes | no | C |
| Zoom | Pinch, double tap, wheel | yes | yes (spike passed) | Covered |
| Zoom | Fit screen, width, height | yes | yes | Covered |
| Zoom | Original size | yes | no | A: one more fit value |
| Zoom | Stretch, smart fit | yes | no | Skip: distort or rarely chosen |
| Zoom | Zoom start side | yes | no | A: a right-to-left page should open on its right edge when zoomed; check `zoomimage`'s API |
| Zoom | Navigate to pan | yes | pager takes over at the page edge | Skip: the hand-off already works |
| Zoom | Crop borders | yes | no | B: own small module with unit tests, like the slicing |
| Strips | Side padding, double-tap and zoom-out switches | yes | column capped at a readable width | Skip |
| Wide pages | Split into two halves | yes | no | B: reuses the slice math; most useful on a compact window |
| Wide pages | Rotate to fit | yes | no | B: `graphicsLayer` rotation |
| Flow | Next chapter after the last page | yes | yes | Covered |
| Flow | Transition page, "no next chapter", missing-chapter count | yes | no | A: `EntryRef.number` is a `Double`, the gap is arithmetic |
| Flow | Skip read chapters | yes | no | A: one setting on `nextEntry` |
| Flow | Skip filtered, skip duplicates | yes | no | C: duplicates need source data; filtered follows [0026](../adr/0026-hide-by-keyword-and-channel.md) |
| Flow | Preload pages and next chapter | yes | yes | Covered |
| Flow | Load ahead only on Wi-Fi | yes | no | A: preload honours the data saver (`networkImagesBlocked`) |
| Flow | Download ahead, delete after read | yes | downloads later | C: with the downloads issue |
| Loading | Retry a failed page | yes | only "format not supported" | A: error page with Retry and Open in browser |
| Loading | Page list cache | yes | yes ([0062](../adr/0062-cache-spares-the-sources.md)) | Covered |
| Loading | Local archive, folder, EPUB | yes | no | Skip: no source code in this repo ([0003](../adr/0003-extension-trust.md)); a local reader would be its own product decision |
| Chrome | Top and bottom bar, slider, previous/next chapter | yes | yes | Covered |
| Chrome | Slider and chapter buttons swap in RTL | yes | not stated | A: say so in the plan |
| Chrome | Page number while bars are hidden | yes | no (slider is in the bar) | A: small "7 / 20" chip, switchable |
| Chrome | Settings sheet | three pages | a settings button | A: bottom sheet on compact, side sheet on expanded ([follow M3 adaptive](../adr/0046-material3-adaptive-feed-first.md)) |
| Chrome | Bookmark the chapter | yes | `Bookmarks` exists | B: check it takes series entries |
| Display | Fullscreen | yes | no | B: Android immersive, desktop `WindowMode` |
| Display | Keep screen on | yes | `KeepAwake` exists for playback | A: extend `awakeFor` to the reader |
| Display | Reader background | white, black, gray, auto | no | A |
| Display | Page-turn animation, flash for e-ink, show mode on open | yes | no | Skip |
| Colour | Brightness | yes | player has levels ([0044](../adr/0044-player-gesture-levels.md)) | C: reuse the same pattern |
| Colour | Grayscale, invert | yes | no | B: a Compose `ColorFilter` on the page |
| Colour | RGBA filter and blend modes | yes | no | Skip |
| Actions | Save, share, copy a page | yes | no | B: a platform interface, as `PlayerPlatform` |
| Actions | Set as cover | yes | no | Skip: no cover editing in the app |
| Progress | Resume at the page; finished at the last page | yes | yes | Covered |
| Progress | Tracker update on chapter read | yes | tracking is a prototype (#145) | B: make "chapter finished" the same event as an episode finished |
| Formats | Animated GIF and WebP | yes | first frame on desktop | known gap in 0069 |
| Formats | AVIF, JPEG XL | **[unverified]** | fails on desktop (spike) | known gap in 0069 |
| Network | Chapter headers, proxy, DoH for images | per source | `Pages.headers`, Coil through the app's client | Tyba only |
| Renderer | WebGPU shaders, upscalers, 12 animations | yes | no | Skip: Android only, niche, very large |

## 3. Recommendation

**Tier A: put in the reader step.** Each is small and changes the first version's shape.
1. Chapter transition page: finished and next chapter, the missing-chapter count, a "no next chapter" end.
2. Page chip ("7 / 20") while the bars are hidden; slider and chapter buttons reverse in right to left.
3. Error page per image: Retry and Open in browser.
4. Zoom start side, and "original size" as a fit value.
5. Reader background (black, white, gray, automatic) and keep screen on (extend `KeepAwake`).
6. Preload obeys the data saver.
7. Tap zones: keep the edge layout, add invert and off; a strip scrolls by about 3/4 of the viewport on tap, space and Page Down.
8. "Skip chapters already read" for next chapter.

**Tier B: later in #144, after the reader reads the fake comic.** Split or rotate wide pages; crop borders; page actions (save, share, copy; right click on desktop, long press on touch); fullscreen; grayscale and invert; chapter bookmark; tracking hook.

**Tier C: own issues.** Chapter downloads with download-ahead and delete-after-read; orientation lock and volume keys (Android); brightness; more tap-zone layouts; skip duplicates.

**Skip.** WebGPU renderer, page-turn animations and e-ink flash, stretch and smart fit, RGBA filter, side slider, local archive reader, set as cover, vertical one-page-per-screen mode.

How to record it: Tier A and B only add to what ADR 0069 says, so an amendment section in 0069 plus plan steps is enough; nothing in the ADR is contradicted. The plan's reader step would split into "reader core" and "reader polish (Tier B)".

## 4. Open points for the decision
- Wide pages on a compact window: split (Mihon's way, reads like a normal page) or rotate (keeps the spread whole). Split fits the slicing code already planned; rotate is simpler. Pick one for Tier B.
- Skip read: default off, as in Mihon, or on? A comic read from the series page's Continue button already moves on from history ([0067](../adr/0067-series-continue-from-history.md)), so off is safe.